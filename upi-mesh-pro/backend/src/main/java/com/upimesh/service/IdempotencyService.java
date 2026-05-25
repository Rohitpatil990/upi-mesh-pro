package com.upimesh.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory atomic idempotency cache.
 *
 * Contract:
 *   - claim(hash) returns true on FIRST caller, false thereafter (within TTL)
 *   - operation is ATOMIC: 100 concurrent callers → exactly one true
 *
 * This is what kills the "three bridges deliver simultaneously" problem.
 * ConcurrentHashMap.putIfAbsent is the JVM-local equivalent of Redis
 * `SET key NX EX ttl`. In a multi-instance deployment swap this implementation
 * with a RedisTemplate-backed one and SETNX; semantics are identical.
 */
@Service
public class IdempotencyService {

    private final Map<String, Instant> seen = new ConcurrentHashMap<>();
    private final AtomicLong claimedCount = new AtomicLong();
    private final AtomicLong rejectedCount = new AtomicLong();

    @Value("${upi.mesh.idempotency-ttl-seconds:86400}")
    private long ttlSeconds;

    public boolean claim(String packetHash) {
        Instant prev = seen.putIfAbsent(packetHash, Instant.now());
        if (prev == null) { claimedCount.incrementAndGet(); return true; }
        rejectedCount.incrementAndGet();
        return false;
    }

    /**
     * Release a claim — call this if downstream processing failed and you
     * intend to retry. Without this the packet would be permanently dedup'd.
     */
    public void release(String packetHash) {
        seen.remove(packetHash);
    }

    public int size() { return seen.size(); }
    public long getClaimedCount() { return claimedCount.get(); }
    public long getRejectedCount() { return rejectedCount.get(); }

    @Scheduled(fixedDelay = 60_000)
    public void evictExpired() {
        Instant cutoff = Instant.now().minusSeconds(ttlSeconds);
        seen.entrySet().removeIf(e -> e.getValue().isBefore(cutoff));
    }

    public void clear() {
        seen.clear();
        claimedCount.set(0);
        rejectedCount.set(0);
    }
}
