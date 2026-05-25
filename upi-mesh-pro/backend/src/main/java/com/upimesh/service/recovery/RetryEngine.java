package com.upimesh.service.recovery;

import com.upimesh.model.MeshPacket;
import com.upimesh.model.entity.RetryQueueItem;
import com.upimesh.model.enums.PacketStatus;
import com.upimesh.repository.RetryQueueRepository;
import com.upimesh.service.websocket.MeshEventBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Intelligent recovery engine.
 *
 * Lifecycle:
 *   1. BridgeIngestionService catches a transient failure → enqueue(packetHash, packet, ...)
 *   2. RetryEngine.poll() runs every 5s, pulls due items, retries via the
 *      same ingestion pipeline.
 *   3. On success: mark SETTLED in retry queue and forget.
 *   4. On failure: compute next backoff with jitter, increment attempt counter.
 *   5. After maxAttempts: mark PERMANENTLY_FAILED, fire analytics event.
 *
 * Backoff formula:
 *   delay = min(maxDelay, baseDelay * 2^attempts)
 *   jittered = delay * (1 + (rand(-1,1) * jitterFactor))
 *
 * This is the AWS recommended "full jitter" variant — minimizes thundering
 * herd when the backend was unreachable for a window and many retries
 * become eligible simultaneously.
 */
@Service
public class RetryEngine {

    private static final Logger log = LoggerFactory.getLogger(RetryEngine.class);

    private final RetryQueueRepository retryRepo;
    private final MeshEventBroadcaster broadcaster;

    @Autowired @Lazy
    private com.upimesh.service.BridgeIngestionService ingestion;

    @Value("${upi.retry.max-attempts:5}")
    private int maxAttempts;

    @Value("${upi.retry.base-delay-ms:1000}")
    private long baseDelayMs;

    @Value("${upi.retry.max-delay-ms:60000}")
    private long maxDelayMs;

    @Value("${upi.retry.jitter-factor:0.3}")
    private double jitterFactor;

    private final AtomicLong totalRetries = new AtomicLong();
    private final AtomicLong totalSuccesses = new AtomicLong();
    private final AtomicLong totalPermFailures = new AtomicLong();

    public RetryEngine(RetryQueueRepository retryRepo, MeshEventBroadcaster broadcaster) {
        this.retryRepo = retryRepo;
        this.broadcaster = broadcaster;
    }

    @Transactional
    public void enqueue(String packetHash, MeshPacket packet,
                        String bridgeNodeId, int hopCount, String error) {
        if (retryRepo.findByPacketHash(packetHash).isPresent()) return;
        RetryQueueItem item = RetryQueueItem.builder()
                .packetHash(packetHash)
                .packetId(packet.getPacketId())
                .ciphertext(packet.getCiphertext())
                .bridgeNodeId(bridgeNodeId)
                .hopCount(hopCount)
                .attempts(0)
                .lastError(error)
                .nextAttemptAt(Instant.now().plusMillis(baseDelayMs))
                .status(PacketStatus.RETRYING)
                .build();
        retryRepo.save(item);
        log.info("[Retry] enqueued hash={} error={}", packetHash.substring(0, 12) + "...", error);
        broadcaster.broadcast("RETRY_ENQUEUED", Map.of(
                "packetHash", packetHash, "error", error == null ? "" : error));
    }

    @Scheduled(fixedDelay = 5_000)
    public void poll() {
        List<RetryQueueItem> due = retryRepo.findDueForRetry(Instant.now(), PageRequest.of(0, 50));
        if (due.isEmpty()) return;
        log.debug("[Retry] picked {} due items", due.size());
        for (RetryQueueItem item : due) {
            processItemAsync(item);
        }
    }

    @Async("retryExecutor")
    public void processItemAsync(RetryQueueItem item) {
        attemptOne(item);
    }

    @Transactional
    public void attemptOne(RetryQueueItem item) {
        totalRetries.incrementAndGet();
        item.setAttempts(item.getAttempts() + 1);
        item.setLastAttemptAt(Instant.now());
        try {
            MeshPacket pkt = MeshPacket.builder()
                    .packetId(item.getPacketId())
                    .ttl(0)
                    .createdAt(item.getCreatedAt().toEpochMilli())
                    .ciphertext(item.getCiphertext())
                    .build();
            var result = ingestion.ingestForRetry(pkt, item.getBridgeNodeId(),
                    item.getHopCount() == null ? 0 : item.getHopCount());

            switch (result.getOutcome()) {
                case SETTLED, DUPLICATE -> {
                    item.setStatus(PacketStatus.SETTLED);
                    retryRepo.save(item);
                    totalSuccesses.incrementAndGet();
                    log.info("[Retry] hash={} succeeded after {} attempts",
                            item.getPacketHash().substring(0, 12) + "...", item.getAttempts());
                    broadcaster.broadcast("RETRY_SUCCESS", Map.of(
                            "packetHash", item.getPacketHash(),
                            "attempts", item.getAttempts()));
                }
                case INVALID -> {
                    item.setStatus(PacketStatus.PERMANENTLY_FAILED);
                    item.setLastError("permanent_invalid: " + result.getReason());
                    retryRepo.save(item);
                    totalPermFailures.incrementAndGet();
                    broadcaster.broadcast("RETRY_FAILED", Map.of(
                            "packetHash", item.getPacketHash(),
                            "reason", item.getLastError()));
                }
                default -> scheduleNext(item, result.getReason());
            }
        } catch (Exception e) {
            scheduleNext(item, e.getMessage());
        }
    }

    private void scheduleNext(RetryQueueItem item, String error) {
        item.setLastError(error == null ? "transient_failure" : error);
        if (item.getAttempts() >= maxAttempts) {
            item.setStatus(PacketStatus.PERMANENTLY_FAILED);
            retryRepo.save(item);
            totalPermFailures.incrementAndGet();
            log.warn("[Retry] hash={} exhausted {} attempts, marked PERMANENTLY_FAILED",
                    item.getPacketHash().substring(0, 12) + "...", maxAttempts);
            broadcaster.broadcast("RETRY_EXHAUSTED", Map.of(
                    "packetHash", item.getPacketHash(),
                    "attempts", item.getAttempts(),
                    "lastError", item.getLastError()));
            return;
        }
        long delay = computeBackoffMs(item.getAttempts());
        item.setNextAttemptAt(Instant.now().plusMillis(delay));
        retryRepo.save(item);
        log.info("[Retry] hash={} attempt={} next-in={}ms error={}",
                item.getPacketHash().substring(0, 12) + "...",
                item.getAttempts(), delay, error);
    }

    /** Exponential backoff with full-jitter. */
    public long computeBackoffMs(int attempts) {
        long exp = (long) Math.min(maxDelayMs, baseDelayMs * Math.pow(2, attempts));
        double rand = ThreadLocalRandom.current().nextDouble(-1.0, 1.0);
        long jittered = (long) (exp * (1.0 + rand * jitterFactor));
        return Math.max(baseDelayMs, Math.min(maxDelayMs, jittered));
    }

    public Map<String, Object> analytics() {
        return Map.of(
                "queueDepth", retryRepo.countByStatus(PacketStatus.RETRYING),
                "totalRetries", totalRetries.get(),
                "totalSuccesses", totalSuccesses.get(),
                "totalPermFailures", totalPermFailures.get(),
                "successRate", totalRetries.get() == 0 ? 0.0
                        : (double) totalSuccesses.get() / totalRetries.get()
        );
    }
}
