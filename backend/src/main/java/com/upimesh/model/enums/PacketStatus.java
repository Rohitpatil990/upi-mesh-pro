package com.upimesh.model.enums;

/**
 * Lifecycle of a packet inside the system.
 *
 * INJECTED       — sender created the packet and handed to first device
 * PROPAGATING    — currently being relayed across mesh nodes
 * QUEUED         — waiting in offline outbox to be flushed
 * IN_FLIGHT      — bridge picked it up, posting to backend
 * SETTLED        — successfully credited/debited on backend ledger
 * DUPLICATE      — rejected because hash already settled (idempotency win)
 * REJECTED       — failed business validation (insufficient funds, etc.)
 * INVALID        — tampered / replay / decryption failed
 * RETRYING       — temporary failure, queued for backoff retry
 * PERMANENTLY_FAILED — exhausted max retries
 * EXPIRED        — TTL or freshness window elapsed
 */
public enum PacketStatus {
    INJECTED,
    PROPAGATING,
    QUEUED,
    IN_FLIGHT,
    SETTLED,
    DUPLICATE,
    REJECTED,
    INVALID,
    RETRYING,
    PERMANENTLY_FAILED,
    EXPIRED
}
