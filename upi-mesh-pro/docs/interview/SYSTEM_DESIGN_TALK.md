# 5-minute whiteboard pitch — UPI Mesh Pro

Memorize this. When the interviewer says "tell me about a project", this is the script.

---

## ⏱ 0:00 — The hook (15 seconds)

> "I built a UPI payment system that works *without internet*. Phones gossip encrypted payment packets over Bluetooth mesh; the packets eventually hop to a phone that has internet, which uploads them to my backend; the backend decrypts, deduplicates, and settles. Three hard distributed-systems problems baked into one ~7000-line project. Let me draw it."

---

## ⏱ 0:15 — Draw the picture (45 seconds)

```
[ Alice (offline) ] ─── BLE ──▶ [ stranger ] ──▶ [ stranger ] ──▶ [ bridge — has 4G ]
                                                                          │
                                                                          ▼  HTTPS
                                                                  [ Spring Boot backend ]
                                                                          │
                                                                          ▼
                                                                  [ PostgreSQL ledger ]
```

> "Alice's payment is a `PaymentInstruction` — sender, receiver, amount, nonce, signedAt. We hybrid-encrypt it: fresh AES-256 key per packet, AES-GCM encrypts the JSON, RSA-OAEP encrypts the AES key with the server's public key. Wrap that in a `MeshPacket` with TTL and signature. Hand it to nearest phone. Each phone gossips to neighbours; TTL decrements. Eventually a bridge phone gets internet."

---

## ⏱ 1:00 — Problem 1: untrusted intermediates (45 seconds)

> "Random stranger's phone is carrying my payment. Three threats: (1) read amount, (2) tamper amount, (3) replay later. Solved with **hybrid RSA + AES-GCM**. RSA gives us only-server-can-decrypt. GCM gives us authenticated encryption — bit-flip anywhere and decryption throws. Replay is harder: every packet has a UUID `nonce` and `signedAt` timestamp inside the encrypted payload — outside the AES tag means an attacker can't modify them without breaking decryption. Backend rejects anything older than 24h."

---

## ⏱ 1:45 — Problem 2: duplicate-storm (60 seconds)

> "This is the fun one. Imagine three bridge phones simultaneously walk outside, all carrying the same packet, all POST `/bridge/ingest` within milliseconds. Naïve code debits Alice three times. I solved it with **idempotency on SHA-256(ciphertext)** — that's the canonical key. First thing the backend does on receive is compute the hash and `putIfAbsent` into a ConcurrentHashMap.

> One thread wins, two get `DUPLICATE_DROPPED` — they never even reach the decryption stage. That's by design: dedupe before spending CPU on RSA.

> Defense in depth: there's also a `UNIQUE INDEX` on `transactions.packet_hash` in Postgres, plus a `@Version` optimistic lock on the Account entity. Even if every prior layer fails, the database rejects the second INSERT.

> I wrote a JUnit test that fires 3 threads at the same packet with a `CountDownLatch`. The assertions: exactly 1 SETTLED, exactly 2 DUPLICATE, sender debited exactly once."

---

## ⏱ 2:45 — Problem 3: eventual consistency (45 seconds)

> "Bridge node could lose 4G mid-upload. Backend could be momentarily down. Standard problem. I built a **retry engine** — durable Postgres queue, scheduled poller, exponential backoff with full-jitter to avoid thundering herd. AWS recommends jitter factor 0.3, that's what I use. Max 5 attempts, then `PERMANENTLY_FAILED` with analytics event. All visible on a live dashboard."

---

## ⏱ 3:30 — The fraud layer (45 seconds)

> "On top of all this I built a **fraud detection engine**. Six weighted rules: velocity (more than N tx per minute from same sender), suspicious amount (this tx > 5× recent average), replay attempts, burst relay, blocked-route bypass, future-dated abuse. Each rule contributes to a 0-100 risk score, mapped to LOW/MEDIUM/HIGH/CRITICAL.

> Devices have a trust score that decays on bad behavior — replay attempt -10, tampered packet -20. Drop below 30 and the device is auto-blocked; any future packet through it is rejected pre-decrypt. WebSocket pushes fraud alerts live to the dashboard."

---

## ⏱ 4:15 — Routing, frontend, deployment (30 seconds)

> "Mesh routing supports three pluggable algorithms — Dijkstra (default), BFS, and reliability-first — with edge weight = α · (100 − trustScore) + (1 − α) · latency. Failed nodes are auto-bypassed.

> Frontend is React + Tailwind + React Flow for the live topology graph + Recharts for analytics. WebSocket streams every event in real time.

> Deployment is multi-stage Docker + docker-compose for one-command bring-up; Kubernetes manifests with HPA for production. Prometheus + Grafana for observability."

---

## ⏱ 4:45 — Honest scope statement (15 seconds)

> "What's not production: the server RSA key regenerates on startup — in prod it'd live in an HSM. The bridge endpoint is open — production needs mTLS. And the design has an inherent limitation: a malicious sender CAN double-spend offline, because the receiver has no way to verify the funds without internet. Real systems solve this with pre-funded wallets — UPI Lite uses the same approach. I document that explicitly in the README."

---

## ⏱ 5:00 — Pause for questions

Anticipated follow-ups:
- *"Walk me through the idempotency test."* → answer = Q1 in INTERVIEW_QA
- *"How would you scale to 100k RPS?"* → answer = Q16
- *"What did you find hardest?"* → answer = Q20
- *"What's the next thing you'd build?"* → "Native Android sender using BLE GATT; Ed25519 signatures; pre-funded wallet for double-spend resistance."

---

## What makes this pitch work

1. **Concrete first** — drew the picture in 45 seconds. Interviewer can picture the system before any abstract claims.
2. **Three named problems, three named solutions** — pattern-matches how engineers think.
3. **Specifics, not platitudes** — "SHA-256(ciphertext) putIfAbsent" beats "we handle duplicates".
4. **Defense in depth shown** — single solution = junior. Three-layer solution = senior thinking.
5. **Owned limitations** — admitting the double-spend problem upfront signals maturity.
