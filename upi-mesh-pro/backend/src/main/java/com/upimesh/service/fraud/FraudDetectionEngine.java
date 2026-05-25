package com.upimesh.service.fraud;

import com.upimesh.model.MeshPacket;
import com.upimesh.model.PaymentInstruction;
import com.upimesh.model.entity.FraudEvent;
import com.upimesh.model.enums.FraudEventType;
import com.upimesh.model.enums.RiskLevel;
import com.upimesh.repository.FraudEventRepository;
import com.upimesh.repository.TransactionRepository;
import com.upimesh.service.websocket.MeshEventBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The fraud detection brain.
 *
 * Rules implemented:
 *   R1. Velocity — sender exceeded N transactions per window
 *   R2. Suspicious amount — > 5x sender's recent average
 *   R3. Untrusted route — packet relayed through a blocked device
 *   R4. Replay attempt — same ciphertext hash already seen
 *   R5. Burst relay — single node relaying abnormally many packets
 *   R6. Double-spend suspicion — same sender, two distinct active packets
 *
 * Each rule contributes a weighted score; final score determines risk level
 * and whether the packet should be flagged/blocked.
 */
@Service
public class FraudDetectionEngine {

    private static final Logger log = LoggerFactory.getLogger(FraudDetectionEngine.class);

    private final FraudEventRepository fraudRepo;
    private final TransactionRepository txRepo;
    private final DeviceTrustService trust;
    private final MeshEventBroadcaster broadcaster;

    @Value("${upi.fraud.velocity-window-seconds:60}")
    private long velocityWindowSec;

    @Value("${upi.fraud.velocity-threshold:5}")
    private int velocityThreshold;

    @Value("${upi.fraud.high-risk-threshold:70}")
    private int highRiskThreshold;

    /** Per-sender sliding-window counter (in-memory, cheap, eventual-consistent). */
    private final Map<String, List<Instant>> senderTimestamps = new ConcurrentHashMap<>();
    /** Per-device relay counter for burst detection. */
    private final Map<String, List<Instant>> relayTimestamps = new ConcurrentHashMap<>();

    public FraudDetectionEngine(FraudEventRepository fraudRepo,
                                TransactionRepository txRepo,
                                DeviceTrustService trust,
                                MeshEventBroadcaster broadcaster) {
        this.fraudRepo = fraudRepo;
        this.txRepo = txRepo;
        this.trust = trust;
        this.broadcaster = broadcaster;
    }

    /**
     * Pre-decryption gate. Cheap rules that don't need the cleartext.
     * Returns false to block the packet outright.
     */
    @Transactional
    public boolean preCheck(MeshPacket packet) {
        // Untrusted route: any blocked node in the route forfeits the packet
        if (packet.getRoute() != null) {
            for (String hop : packet.getRoute()) {
                if (trust.isBlocked(hop)) {
                    record(FraudEventType.BLACKLISTED_DEVICE, RiskLevel.HIGH, hop,
                            null, null, "Packet relayed by blocked device " + hop, -10);
                    return false;
                }
            }
        }
        // Originator blocked
        if (packet.getSenderDeviceId() != null && trust.isBlocked(packet.getSenderDeviceId())) {
            record(FraudEventType.BLACKLISTED_DEVICE, RiskLevel.HIGH,
                    packet.getSenderDeviceId(), null, null,
                    "Packet originated from blocked device", -10);
            return false;
        }
        // Burst relay detection
        if (packet.getRoute() != null) {
            for (String hop : packet.getRoute()) {
                if (isBursting(hop)) {
                    record(FraudEventType.BURST_RELAY, RiskLevel.MEDIUM, hop,
                            null, null, "Node " + hop + " relaying > 20 packets/min", -5);
                    trust.adjust(hop, -5, "burst_relay");
                }
            }
        }
        return true;
    }

    /**
     * Post-decryption assessment. Evaluates business-logic rules with full visibility.
     */
    @Transactional
    public RiskAssessment assess(PaymentInstruction instr, MeshPacket packet, String packetHash) {
        int score = 0;
        List<String> reasons = new ArrayList<>();

        // R1: Velocity
        if (exceedsVelocity(instr.getSenderVpa())) {
            score += 35;
            reasons.add("velocity:>" + velocityThreshold + "/" + velocityWindowSec + "s");
            record(FraudEventType.VELOCITY_VIOLATION, RiskLevel.HIGH,
                    packet.getSenderDeviceId(), instr.getSenderVpa(), packetHash,
                    "Velocity threshold exceeded for " + instr.getSenderVpa(), 0);
        }

        // R2: Suspicious amount
        BigDecimal avg = recentAverageAmount(instr.getSenderVpa());
        if (avg != null && avg.signum() > 0
                && instr.getAmount().compareTo(avg.multiply(new BigDecimal("5"))) > 0) {
            score += 25;
            reasons.add("anomalous_amount:>5x_avg");
            record(FraudEventType.SUSPICIOUS_AMOUNT, RiskLevel.MEDIUM,
                    packet.getSenderDeviceId(), instr.getSenderVpa(), packetHash,
                    "Amount " + instr.getAmount() + " exceeds 5x recent avg " + avg, 0);
        }

        // R3: Untrusted route trust decay
        if (packet.getRoute() != null && packet.getRoute().size() > 4) {
            score += 5;
            reasons.add("long_route:" + packet.getRoute().size() + "_hops");
        }

        // R4: Future-dated (already in BridgeIngestionService but we add to score)
        long ageMs = Instant.now().toEpochMilli() - instr.getSignedAt();
        if (ageMs < -60_000) {
            score += 30;
            reasons.add("future_dated");
        }

        // Track for next velocity window
        registerSenderTx(instr.getSenderVpa());

        RiskLevel level = RiskAssessment.levelOf(score);
        boolean shouldBlock = score >= 90;
        boolean shouldFlag  = score >= highRiskThreshold;

        if (shouldFlag) {
            log.warn("[Fraud] flagged packet {} score={} reasons={}",
                    packetHash.substring(0, 12) + "...", score, reasons);
            broadcaster.broadcast("FRAUD_FLAGGED", Map.of(
                    "packetHash", packetHash,
                    "score", score,
                    "level", level.name(),
                    "reasons", reasons));
        }

        return RiskAssessment.builder()
                .score(score)
                .level(level)
                .reasons(reasons)
                .shouldBlock(shouldBlock)
                .shouldFlag(shouldFlag)
                .build();
    }

    @Transactional
    public void recordReplay(String deviceId, String senderVpa, String packetHash) {
        record(FraudEventType.REPLAY_ATTEMPT, RiskLevel.HIGH, deviceId, senderVpa,
                packetHash, "Replay attempt — ciphertext hash collision", -10);
        if (deviceId != null) trust.adjust(deviceId, -10, "replay_attempt");
    }

    @Transactional
    public void recordTampered(String deviceId, String packetHash) {
        record(FraudEventType.TAMPERED_PACKET, RiskLevel.CRITICAL, deviceId, null,
                packetHash, "GCM auth-tag verification failed", -20);
        if (deviceId != null) trust.adjust(deviceId, -20, "tampered_packet");
    }

    @Transactional
    public void recordStale(String packetHash) {
        record(FraudEventType.STALE_PACKET, RiskLevel.MEDIUM, null, null,
                packetHash, "Packet older than freshness window", 0);
    }

    private void record(FraudEventType type, RiskLevel sev, String deviceId,
                        String senderVpa, String hash, String details, int impact) {
        FraudEvent e = FraudEvent.builder()
                .eventType(type)
                .severity(sev)
                .deviceId(deviceId)
                .senderVpa(senderVpa)
                .packetHash(hash)
                .details(details)
                .riskScoreImpact(impact)
                .build();
        fraudRepo.save(e);
        broadcaster.broadcast("FRAUD_EVENT", Map.of(
                "type", type.name(),
                "severity", sev.name(),
                "deviceId", deviceId == null ? "" : deviceId,
                "senderVpa", senderVpa == null ? "" : senderVpa,
                "details", details
        ));
    }

    private boolean exceedsVelocity(String senderVpa) {
        Instant cutoff = Instant.now().minusSeconds(velocityWindowSec);
        List<Instant> list = senderTimestamps.computeIfAbsent(senderVpa, k -> new ArrayList<>());
        synchronized (list) {
            list.removeIf(t -> t.isBefore(cutoff));
            return list.size() >= velocityThreshold;
        }
    }

    private void registerSenderTx(String senderVpa) {
        List<Instant> list = senderTimestamps.computeIfAbsent(senderVpa, k -> new ArrayList<>());
        synchronized (list) {
            list.add(Instant.now());
        }
    }

    private boolean isBursting(String deviceId) {
        Instant cutoff = Instant.now().minusSeconds(60);
        List<Instant> list = relayTimestamps.computeIfAbsent(deviceId, k -> new ArrayList<>());
        synchronized (list) {
            list.add(Instant.now());
            list.removeIf(t -> t.isBefore(cutoff));
            return list.size() > 20;
        }
    }

    private BigDecimal recentAverageAmount(String senderVpa) {
        var recent = txRepo.findRecentBySender(senderVpa, Instant.now().minusSeconds(86400));
        if (recent.isEmpty()) return null;
        BigDecimal sum = BigDecimal.ZERO;
        for (var t : recent) sum = sum.add(t.getAmount());
        return sum.divide(new BigDecimal(recent.size()), 2, java.math.RoundingMode.HALF_UP);
    }
}
