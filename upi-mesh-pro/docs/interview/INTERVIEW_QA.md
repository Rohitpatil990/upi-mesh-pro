# Interview Q&A — UPI Mesh Pro

25 questions interviewers (especially at Goldman Sachs / PayU / Razorpay / Stripe-tier infra teams) actually ask, grouped by topic. The answers are written as if you're talking — keep them short in the room, expand on follow-ups.

---

## A. Distributed Systems

### Q1 — How do you guarantee a payment settles **exactly once** when multiple bridges deliver the same packet simultaneously?

Three layers of defense:

1. **Idempotency cache** — `ConcurrentHashMap.putIfAbsent(SHA-256(ciphertext), now)`. The atomic operation returns `null` for the first caller and the existing entry for everyone else. So in a 100-thread race, exactly one thread proceeds; the rest short-circuit as `DUPLICATE_DROPPED`. In multi-instance deployments this becomes Redis `SET key NX EX 86400` — identical semantics.

2. **Optimistic `@Version` lock** on the `Account` entity — defense in depth. If two threads somehow get past the cache, the second commit fails with `OptimisticLockException` rather than corrupting the balance.

3. **Unique index** on `transactions.packet_hash` — the database itself is the final guardrail. Even if every other layer fails, the second INSERT throws `DataIntegrityViolationException`.

The hash is **on the ciphertext, not the cleartext or packetId** — packetId can be rewritten by a malicious intermediate; cleartext requires decryption first (we want to dedupe before spending CPU on RSA).

### Q2 — What's the CAP trade-off?

**AP with eventual consistency.** During a partition between bridge and backend, the system stays **available** (bridges accept packets, queue them) but **diverges from instant consistency**. Once connectivity returns, the retry engine guarantees eventual settlement. Each individual settlement is **strongly consistent within a single PostgreSQL transaction** — debit + credit + ledger insert atomic.

### Q3 — How does the retry engine prevent thundering herd?

AWS-style **full-jitter exponential backoff**:

```
delay = min(maxDelay, baseDelay × 2^attempts)
final = delay × (1 + rand(-1, +1) × 0.3)
```

When the backend recovers from a 10-minute outage, instead of every retry firing at `t = now + 1s` (which would re-crash it), they're smeared across a ±30% window per attempt. Combined with a bounded `retryExecutor` pool, the recovery is graceful.

### Q4 — Why a separate retry queue instead of doing it in-memory?

Durability. If the JVM crashes mid-retry, in-memory state is lost; the PostgreSQL `retry_queue` survives restart. Also: **observability** — we can query the queue, alert on growth, expose it in the dashboard.

### Q5 — What happens if the sender's account is empty when the packet finally arrives?

The settlement returns `REJECTED` with `insufficient_funds`. A row is written to the ledger with `status=REJECTED`. The receiver doesn't get the money. This is an **inherent limitation of the "no internet anywhere" design** — there's no way to verify the sender's balance at the moment of transmission. Real systems (UPI Lite, NFC EMV) solve this by pre-funding a hardware wallet, so the funds are reserved *before* going offline.

### Q6 — What if the same sender goes to two basements and double-spends?

Same root cause as Q5. The first packet to reach the backend wins; the second is `REJECTED`. The receiver of the rejected one is out of pocket. The fraud engine logs `DOUBLE_SPEND_SUSPECTED` and the sender's device trust score drops sharply. Production fix: pre-funded wallet pattern.

---

## B. Cryptography

### Q7 — Why hybrid encryption? Why not just RSA?

RSA can only encrypt small payloads — for a 2048-bit key, the OAEP-SHA256 max plaintext is **214 bytes**. Our `PaymentInstruction` JSON is typically 200-400 bytes; with optional `note` it easily exceeds the limit. So we use the standard hybrid pattern:

1. Generate a fresh AES-256 key per packet.
2. AES-GCM encrypt the payload (symmetric, fast, authenticated).
3. RSA-OAEP encrypt **just the AES key**.

This is exactly what TLS does for every connection.

### Q8 — Why GCM and not CBC?

**Authenticated encryption.** GCM produces a 16-byte authentication tag computed over the ciphertext and any associated data. If an attacker flips a single bit anywhere in the ciphertext, decryption throws an exception — the tag won't verify.

CBC alone is **malleable** — an attacker can flip bits in ciphertext block N to predictably flip bits in plaintext block N+1. We could pair CBC with HMAC manually, but GCM rolls both into one primitive with hardware acceleration (AES-NI).

### Q9 — Why hash the ciphertext for idempotency, not the packetId or the cleartext?

- **packetId** can be rewritten by a malicious intermediate. Two copies of the same payment could carry different packetIds and we'd settle both. Bad key.
- **Cleartext** requires decryption first. We want to detect duplicates *before* spending CPU on a 3 ms RSA operation. At scale, that's the entire bottleneck.
- **Ciphertext** is authenticated by GCM — tampering changes the hash AND fails decrypt. Two legitimate copies of the same packet have byte-identical ciphertexts (deterministic given same AES key + IV + plaintext, which holds for the duplicate-bridge case).

### Q10 — Where would the server's private key actually live in production?

**Not in process memory.** Production deployments use:
- **AWS CloudHSM / Azure Dedicated HSM** — FIPS 140-2 Level 3 hardware that performs RSA operations without ever exporting the key.
- **AWS KMS / GCP KMS / HashiCorp Vault** — soft-HSM equivalent. Decryption is an API call; the key never crosses the network.
- The application talks to KMS via a connection pool; latency adds ~1-2 ms per decrypt.

### Q11 — What about quantum?

RSA-2048 is broken by Shor's algorithm on a sufficiently large quantum computer (estimated 4096+ logical qubits, currently unbuildable). Production migration paths:
- **Hybrid post-quantum** — wrap the AES key with both RSA-2048 AND Kyber-768 (NIST PQC finalist). Decryption requires both.
- **Stateful hash-based signatures** (LMS, XMSS) for digital signatures.
- We'd swap the `HybridCryptoService` implementation; the rest of the pipeline doesn't care.

---

## C. Database Concurrency

### Q12 — Walk me through the locking strategy in `SettlementService.settle()`.

```java
@Transactional(isolation = REPEATABLE_READ)
public Transaction settle(...) {
    String first  = min(sender, receiver);  // lexicographic order
    String second = max(sender, receiver);
    accounts.findByVpaForUpdate(first);     // SELECT ... FOR UPDATE
    accounts.findByVpaForUpdate(second);    // SELECT ... FOR UPDATE
    // mutate balances, save, insert ledger
}
```

- **Pessimistic `SELECT FOR UPDATE`** — blocks any concurrent writer on the same row. Prevents lost updates.
- **Locks acquired in deterministic order** (alphabetic VPA) — eliminates the classic A→B / B→A deadlock cycle if two settlements run in opposite directions simultaneously.
- **`@Transactional(REPEATABLE_READ)`** — guarantees the balance we read at the top of the method is the balance we mutate.
- **`@Version` on Account** — fallback. If row locking ever bypassed, optimistic-lock check catches it on commit.

### Q13 — Why not just optimistic locking?

The retry loop on `OptimisticLockException` is more expensive than pessimistic locking when contention is high (same account being debited by many concurrent threads). For payment systems with hot accounts (e.g., a merchant receiving thousands of payments / second), the pessimistic approach is cheaper. We use **both** for safety — optimistic is the fallback if pessimistic is ever bypassed.

### Q14 — What's the difference between `READ_COMMITTED` and `REPEATABLE_READ` here?

In `READ_COMMITTED`, a concurrent transaction could update `sender.balance` between our `findById(sender)` and `save(sender)`. In `REPEATABLE_READ`, the row snapshot is stable across the transaction — but in PostgreSQL, `REPEATABLE_READ` may also throw on serialization anomalies. Since we already hold `FOR UPDATE` locks, `REPEATABLE_READ` adds belt-and-braces consistency without much cost.

### Q15 — Why use a partial index on `retry_queue`?

```sql
CREATE INDEX idx_retry_next_attempt ON retry_queue(next_attempt_at)
  WHERE status = 'RETRYING';
```

Only `RETRYING` rows are queried by the retry scheduler. Settled and permanently-failed rows pile up but never appear in the scan. The partial index is small (only the active rows) and stays fast even when the table has millions of historical rows.

---

## D. System Design

### Q16 — How would you scale this to handle a million payments per minute?

Step by step:

1. **Profile**: RSA decrypt is the dominant cost (~3 ms). Everything else is sub-millisecond.
2. **Horizontal scale**: N stateless backend instances behind an L4 LB. Each handles its own ingestion thread pool.
3. **Idempotency** must move to Redis: `SET hash 1 NX EX 86400` is functionally identical to `putIfAbsent`. Use Redis Cluster for HA.
4. **Database**: Write traffic to a primary, reads to replicas. Account table can be **sharded by `hash(vpa)`** if hot accounts emerge.
5. **Kafka for settlement**: ingest decrypts and validates, then publishes to a partitioned topic keyed by `hash(senderVpa)`. Consumers do the actual debit/credit. This gives natural per-account ordering without global locks.
6. **CDN for the public key** — the busiest endpoint is `/server-key`. Push to edge.
7. **HSM connection pool** — KMS calls are the new bottleneck; keep a pool of 64+ persistent connections.

At ~5k RPS per instance × 20 instances + Kafka backbone → 100k+ RPS sustained.

### Q17 — How do you maintain ordering across multiple instances?

We don't need global ordering — payments are independent. Within a single sender, we DO need ordering (so velocity rules work correctly). Solution: **shard Kafka topics by `hash(senderVpa)` mod partitions**. All packets from the same sender hit the same partition → same consumer → serial processing. This is the standard fintech pattern.

### Q18 — What's your observability story?

- **Logs** — structured JSON via SLF4J + Logback, shipped to Loki / ELK / Splunk.
- **Metrics** — Micrometer + Prometheus, scraped from `/actuator/prometheus`. Custom counters: `upi_packets_settled_total`, `upi_packets_duplicate_total`, `upi_fraud_events_total{type=...}`, `upi_retry_queue_depth`. Latency histograms on each pipeline stage.
- **Tracing** — OpenTelemetry spans for `bridge.ingest`, `crypto.decrypt`, `settlement.settle`, `retry.attempt`. Trace ID propagates via `X-Trace-Id` header. Jaeger / Tempo backend.
- **Health** — `/actuator/health/readiness` checks DB + Redis + KMS reachability. `/liveness` is just process up.

### Q19 — How would you A/B test a new fraud rule?

Add a `riskScoreShadow` field. The new rule contributes to `riskScoreShadow` only; `riskScore` stays as the production score. Compare the two in dashboards for a week. Once we're confident, swap them. Critical lesson from real fintech: a misfiring fraud rule blocks legitimate users at 3 AM and you wake up to angry customer-success Slack threads.

---

## E. Behavioral / "Tell me about this project"

### Q20 — What was the hardest part?

Two things:

1. **Getting the concurrent idempotency test right.** It's easy to write code that passes single-threaded tests and silently double-settles under load. I deliberately wrote the 3-bridge race test FIRST, watched it fail, then built the cache + unique index. Three layers of defense, because in fintech "almost never" is "definitely will, once a quarter, at 2 AM."

2. **Deciding what NOT to build.** It's tempting to add Kafka, an ML fraud model, a full mobile app. I scoped to "every component does one thing very well" and documented the production gaps explicitly in the README. Interviewers respect honesty about scope more than padding.

### Q21 — What would you do differently?

- Adopt **Flyway/Liquibase** for DB migrations from day 1. I used `ddl-auto=create-drop` for the demo; bad habit.
- Use **Ed25519** instead of RSA for device signatures — smaller (64 byte sig vs 256), faster on phones.
- Pin **HSM integration** into the architecture earlier; I left it as a "production note" but it changes the latency profile.
- Write **contract tests** between the (planned) mobile app and the bridge endpoint using Pact.

### Q22 — Walk me through what happens in this specific scenario: Alice sends Bob ₹500 in the basement.

1. Alice's phone builds `PaymentInstruction` { sender, receiver, amount, pinHash, nonce, signedAt }.
2. Phone generates a one-time AES-256 key, AES-GCM-encrypts the JSON.
3. Phone RSA-OAEP-encrypts the AES key with the server's public key (cached during previous internet session).
4. Phone signs `(packetId + createdAt + ciphertext)` with its own private key.
5. Phone broadcasts the `MeshPacket` to nearby phones via BLE.
6. Each receiving phone (TTL > 0) decrements TTL and rebroadcasts.
7. Eventually `phone-bridge-1` walks outside, gets 4G, POSTs every packet it holds to `/api/v1/bridge/ingest`.
8. Backend: hash → verify sig → preCheck fraud → claim idempotency → decrypt → freshness → assess fraud → settle.
9. WebSocket pushes `SETTLED` event. Alice's app polls and shows "delivered".
10. If `phone-bridge-2` also has the packet and uploads it 200 ms later: same hash → claim fails → returns `DUPLICATE_DROPPED`. No double settle.

### Q23 — If I gave you 2 weeks to make this production-ready, what would you change?

Week 1:
- Wire HSM/KMS for the server private key
- Replace `ConcurrentHashMap` with Redis cluster
- Replace H2 with PostgreSQL + Flyway migrations
- Add mTLS to `/api/v1/bridge/ingest`
- Per-bridge rate limiting via Bucket4j

Week 2:
- Kafka audit log on every pipeline stage
- OpenTelemetry tracing end-to-end
- Real Ed25519 signatures
- Chaos tests: Toxiproxy network partitions, slow-DB simulation
- SOC 2 / PCI-DSS aware logging (no PII in logs, structured events)

### Q24 — What's the difference between this and Bitcoin / a blockchain?

Different problem class entirely. Blockchain solves **trustless consensus** — no trusted authority decides what's settled. UPI Mesh has a **trusted server** that holds the ledger; mesh is just a transport layer. This means:

- **Latency**: UPI Mesh settles in ~10 ms once the bridge connects. Bitcoin: 10 minutes minimum.
- **Throughput**: UPI Mesh: 100k RPS achievable. Bitcoin: 7 TPS.
- **Energy**: UPI Mesh is laptop-grade. Bitcoin is country-grade.
- **Reversibility**: UPI Mesh ledger can be administratively reversed by the issuer. Bitcoin is final.

The two are complementary, not competing.

### Q25 — Where could this fail catastrophically in production?

Honest list:
1. **KMS regional outage** — every decrypt fails. Mitigation: multi-region KMS replication + circuit breaker.
2. **Postgres primary failover** — 30-60 seconds of write unavailability. Mitigation: retry queue absorbs the gap.
3. **Compromised bridge fleet** — adversary controls a million phones, runs replay storms. Mitigation: rate-limit per device, fraud engine auto-blocks.
4. **Time skew on phones** — phone clock off by hours, every packet is "stale". Mitigation: 24h freshness window is generous; future work: sync via mesh consensus.
5. **Sender private key leak** — attacker can forge signed packets. Mitigation: key rotation, device fingerprinting, anomaly detection.

The interesting answer is always: *"Here's what fails, and here's the monitoring we'd put in place to detect it within 60 seconds."*
