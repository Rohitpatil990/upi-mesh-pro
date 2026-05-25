# Architecture — UPI Mesh Pro

A deep-dive companion to the top-level README. Read this if you need to understand *why* each component exists.

---

## 1. Layered Architecture

```
┌───────────────────────────────────────────────────────────────────┐
│  Presentation       React Dashboard + Swagger UI                  │
├───────────────────────────────────────────────────────────────────┤
│  Edge / Transport   REST (Spring MVC) · WebSocket · CORS · JWT    │
├───────────────────────────────────────────────────────────────────┤
│  Application        Controllers · DTO mapping · Validation        │
├───────────────────────────────────────────────────────────────────┤
│  Domain Services    Ingestion · Settlement · Fraud · Retry ·      │
│                     Crypto · Routing · Mesh                       │
├───────────────────────────────────────────────────────────────────┤
│  Persistence        Spring Data JPA · Hibernate · HikariCP        │
├───────────────────────────────────────────────────────────────────┤
│  Infrastructure     PostgreSQL · Redis (planned) · Prometheus     │
└───────────────────────────────────────────────────────────────────┘
```

**Strict dependency rule**: layer N can only depend on layer N+1 (downward). Controllers never touch repositories; services never construct HTTP responses.

---

## 2. Concurrency Model

### Thread pools (`AsyncConfig`)

| Pool | Core / Max | Queue | Purpose |
|---|---|---|---|
| `ingestionExecutor` | 8 / 32 | 500 | Bridge ingestion — payment critical path |
| `retryExecutor` | 4 / 16 | 1000 | Retry queue workers |
| `meshExecutor` | 4 / 16 | 500 | Gossip propagation |
| `fraudExecutor` | 2 / 8 | 500 | Rule evaluation |

**Isolation matters.** A slow retry must not starve a high-priority ingestion. A CPU-bound fraud rule must not block IO threads. Pools are sized so total threads ≈ 2× CPU at peak.

### Synchronization primitives by component

| Component | Mechanism | Why |
|---|---|---|
| `IdempotencyService` | `ConcurrentHashMap.putIfAbsent` | Lock-free, atomic, ~50 ns |
| `Account` ledger | DB pessimistic `SELECT FOR UPDATE` | Cross-row consistency |
| `Account` defense | JPA `@Version` optimistic lock | Cheap fallback if pessimistic bypassed |
| `Transaction.packet_hash` | DB unique index | Database-enforced invariant |
| Per-device trust | DB row + JPA `@Version` | Multiple threads updating same device |
| Mesh outbox | `synchronized` on VirtualDevice | Simple, low contention |
| Fraud sliding windows | `synchronized (list)` per key | Per-sender locality, no global lock |

### Deadlock avoidance in settlement

When debiting account A and crediting account B, we **always acquire locks in lexicographic order** of the VPA strings:

```java
String first  = sender.compareTo(receiver) < 0 ? sender : receiver;
String second = first.equals(sender) ? receiver : sender;
accounts.findByVpaForUpdate(first);    // FOR UPDATE
accounts.findByVpaForUpdate(second);   // FOR UPDATE
```

This eliminates the classic A→B / B→A deadlock cycle even under heavy parallelism between unrelated transaction pairs.

---

## 3. The Bridge Ingestion Pipeline (line by line)

```
┌─────────────────────────────────────────────────────────────────────┐
│  POST /api/v1/bridge/ingest                                         │
└─────────────────────────────────────────────────────────────────────┘
                          │
                          ▼  BridgeIngestionService.doIngest()
        ┌─────────────────────────────────────────────┐
        │ t0 = System.currentTimeMillis();            │
        │ hash = SHA-256(ciphertext)                  │ ← O(n), cheap
        └─────────────────────────────────────────────┘
                          │
                          ▼  DigitalSignatureService.verify()
        ┌─────────────────────────────────────────────┐
        │ if (signature && !signatures.verify(p)):    │
        │   trust.adjust(senderDevice, -20);          │
        │   return INVALID("bad_signature")            │
        └─────────────────────────────────────────────┘
                          │
                          ▼  FraudDetectionEngine.preCheck()
        ┌─────────────────────────────────────────────┐
        │ for hop in packet.route:                    │
        │   if trust.isBlocked(hop):                  │
        │     log + return INVALID("blocked_route")    │
        │ if isBursting(hop): trust.adjust(-5)         │
        └─────────────────────────────────────────────┘
                          │
                          ▼  IdempotencyService.claim(hash)
        ┌─────────────────────────────────────────────┐
        │ if (seen.putIfAbsent(hash, now) != null):    │
        │   fraud.recordReplay(...)                   │
        │   return DUPLICATE                          │
        └─────────────────────────────────────────────┘
                          │
                          ▼  HybridCryptoService.decrypt()
        ┌─────────────────────────────────────────────┐
        │ rsa.unwrap(encKey) → aesKey                 │
        │ aesGcm.decryptAndVerify(ct, iv, tag)        │
        │ catch → idempotency.release(hash)            │
        │        return INVALID("decryption_failed")   │
        └─────────────────────────────────────────────┘
                          │
                          ▼  Freshness gate
        ┌─────────────────────────────────────────────┐
        │ age = now - instruction.signedAt            │
        │ if age > 24h: INVALID("stale_packet")        │
        │ if age < -5min: INVALID("future_dated")      │
        └─────────────────────────────────────────────┘
                          │
                          ▼  FraudDetectionEngine.assess()
        ┌─────────────────────────────────────────────┐
        │ score = 0                                   │
        │ R1 velocity   → +35                         │
        │ R2 amount     → +25                         │
        │ R3 long route → +5                          │
        │ R4 future-dated → +30                       │
        │ if score >= 90: INVALID("fraud_blocked")    │
        └─────────────────────────────────────────────┘
                          │
                          ▼  SettlementService.settle() @Transactional
        ┌─────────────────────────────────────────────┐
        │ lock(first); lock(second);                  │
        │ if (sender.balance < amount):                │
        │   insert tx(REJECTED, "insufficient_funds") │
        │   throw                                     │
        │ debit → credit → save → insert tx(SETTLED)  │
        │ commit                                      │
        └─────────────────────────────────────────────┘
                          │
                          ▼
        ┌─────────────────────────────────────────────┐
        │ broadcaster.broadcast("SETTLED", ...)       │
        │ return SETTLED(hash, tx, t-t0)              │
        └─────────────────────────────────────────────┘
```

If any settlement step throws an unexpected exception:
- `idempotency.release(hash)` — let retries pass through the cache
- `retry.enqueue(packet, hash, error)` — durable retry queue
- return `RETRYING` to the bridge — bridge will *not* retry locally; backend owns retries

---

## 4. Event-Driven UI

```
Backend service                 MeshEventBroadcaster        React Dashboard
     │                                  │                          │
     │ broadcast("SETTLED", payload)    │                          │
     ├─────────────────────────────────▶│                          │
     │                                  │ for each session:        │
     │                                  │   send TextMessage(JSON) │
     │                                  ├─────────────────────────▶│
     │                                  │                          │ useWebSocket hook
     │                                  │                          │ appends to events[]
     │                                  │                          │ → MeshGraph flashes
     │                                  │                          │ → EventLog rerenders
```

Events emitted:
- `PACKET_INJECTED`, `GOSSIP_ROUND`, `MESH_RESET`
- `SETTLED`, `DUPLICATE`
- `FRAUD_EVENT`, `FRAUD_FLAGGED`
- `RETRY_ENQUEUED`, `RETRY_SUCCESS`, `RETRY_FAILED`, `RETRY_EXHAUSTED`

The dashboard does fine-grained refresh on type — gossip events don't force a transactions reload, settlement events do.

---

## 5. Persistence — why these indexes

```sql
-- THE invariant: one ciphertext, one settlement, forever
CREATE UNIQUE INDEX ux_tx_packet_hash ON transactions(packet_hash);

-- Replay defense (separate from idempotency — see §6)
CREATE UNIQUE INDEX ux_tx_nonce ON transactions(nonce);

-- Velocity-rule SQL: WHERE sender_vpa = ? AND settled_at > ?
CREATE INDEX idx_tx_sender_settled_at ON transactions(sender_vpa, settled_at DESC);

-- Dashboard breakdown queries
CREATE INDEX idx_tx_status ON transactions(status);

-- Retry engine scan
CREATE INDEX idx_retry_next_attempt ON retry_queue(next_attempt_at)
  WHERE status = 'RETRYING';   -- partial index, smaller and faster
```

---

## 6. Nonce vs Hash — two layers of defense

It looks redundant, but they catch different attacks:

| Layer | Captured by | Defeats |
|---|---|---|
| `SHA-256(ciphertext)` | `transactions.packet_hash` UNIQUE | Same encrypted packet delivered N times (race + replay) |
| `UUID nonce` inside payload | `transactions.nonce` UNIQUE | Re-encryption of same intent (e.g., attacker who somehow has the AES key generates a new IV but reuses nonce) |

The nonce is **inside the GCM-authenticated payload** — an attacker who alters it breaks the auth tag. So forgery is impossible without the AES key, which is encrypted to the server.

---

## 7. Why NOT use a queue (Kafka/SQS) for ingestion

Tempting, but:
- The decryption + idempotency claim has to happen *before* the work is queued, otherwise we lose the duplicate-detection window.
- Adding a queue *before* the pipeline means duplicates accumulate in the queue and amplify load.
- The pipeline itself is fast (~6-9 ms p99). Queue adds 5-50 ms overhead.

We DO use queues for:
- **Retry** (durable, persistent, slow)
- **Analytics events** (Kafka in production — every pipeline stage emits an audit record)
- **WebSocket fan-out** (current implementation is broadcast; multi-instance would use Redis pub/sub)

---

## 8. Where production differs

| Component | Demo | Production |
|---|---|---|
| Database | H2 in-memory | PostgreSQL replicated, Aurora preferred |
| Idempotency cache | `ConcurrentHashMap` | Redis Cluster with `SET NX EX` |
| Server private key | regenerated on startup | AWS CloudHSM or KMS, never in JVM memory |
| Bridge auth | none | mutual TLS + signed bridge cert |
| Ledger | accounts table | NPCI integration, real bank cores |
| Telemetry | stdout + actuator | OpenTelemetry → Tempo + Prometheus + Loki |
| Auth | BCrypt + JWT | OAuth2 + SSO + MFA |
| Rate limiting | none | Per-bridge per-IP via Bucket4j or Envoy |
| Audit log | structured logs | Kafka → S3 immutable + Athena |
