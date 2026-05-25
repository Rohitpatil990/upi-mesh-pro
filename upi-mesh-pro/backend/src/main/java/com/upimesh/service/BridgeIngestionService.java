package com.upimesh.service;

import com.upimesh.dto.IngestResponse;
import com.upimesh.exception.DomainExceptions.*;
import com.upimesh.model.MeshPacket;
import com.upimesh.model.PaymentInstruction;
import com.upimesh.model.entity.Transaction;
import com.upimesh.service.crypto.DigitalSignatureService;
import com.upimesh.service.crypto.HybridCryptoService;
import com.upimesh.service.fraud.FraudDetectionEngine;
import com.upimesh.service.fraud.RiskAssessment;
import com.upimesh.service.recovery.RetryEngine;
import com.upimesh.service.settlement.SettlementService;
import com.upimesh.service.websocket.MeshEventBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

/**
 * THE bridge-ingestion pipeline. Every packet a bridge uploads passes
 * through here in this exact order:
 *
 *   1. Hash ciphertext (SHA-256).
 *   2. Verify digital signature (if present).        ← packet authenticity
 *   3. Pre-decryption fraud check (blocked devices, burst).
 *   4. Idempotency claim — DUPLICATE if hash already seen.
 *   5. Decrypt ciphertext (RSA-OAEP unwrap + AES-GCM verify).
 *   6. Freshness check (signedAt within window).
 *   7. Post-decryption fraud assessment — risk score, flag/block.
 *   8. Hand off to SettlementService.
 *
 * Transient errors (DB down, lock timeout) → enqueue for retry.
 * Permanent errors (tamper, stale, blocked) → record and return INVALID.
 */
@Service
public class BridgeIngestionService {

    private static final Logger log = LoggerFactory.getLogger(BridgeIngestionService.class);

    private final HybridCryptoService crypto;
    private final DigitalSignatureService signatures;
    private final IdempotencyService idempotency;
    private final SettlementService settlement;
    private final FraudDetectionEngine fraud;
    private final RetryEngine retry;
    private final MeshEventBroadcaster broadcaster;

    @Value("${upi.mesh.packet-max-age-seconds:86400}")
    private long maxAgeSeconds;

    @Value("${upi.mesh.clock-skew-tolerance-seconds:300}")
    private long clockSkew;

    public BridgeIngestionService(HybridCryptoService crypto,
                                  DigitalSignatureService signatures,
                                  IdempotencyService idempotency,
                                  SettlementService settlement,
                                  FraudDetectionEngine fraud,
                                  RetryEngine retry,
                                  MeshEventBroadcaster broadcaster) {
        this.crypto = crypto;
        this.signatures = signatures;
        this.idempotency = idempotency;
        this.settlement = settlement;
        this.fraud = fraud;
        this.retry = retry;
        this.broadcaster = broadcaster;
    }

    public IngestResponse ingest(MeshPacket packet, String bridgeNodeId, int hopCount) {
        return doIngest(packet, bridgeNodeId, hopCount, false);
    }

    /** Called by RetryEngine — same pipeline, but failures don't re-enqueue. */
    public IngestResponse ingestForRetry(MeshPacket packet, String bridgeNodeId, int hopCount) {
        return doIngest(packet, bridgeNodeId, hopCount, true);
    }

    private IngestResponse doIngest(MeshPacket packet, String bridgeNodeId, int hopCount, boolean isRetry) {
        long t0 = System.currentTimeMillis();
        String hash = "?";
        try {
            hash = crypto.hashCiphertext(packet.getCiphertext());
            final String hashShort = hash.substring(0, 12) + "...";

            // 2. Signature verification
            if (!signatures.verify(packet)) {
                log.warn("[Ingest] {} signature INVALID", hashShort);
                fraud.recordTampered(packet.getSenderDeviceId(), hash);
                return IngestResponse.invalid(hash, "bad_signature", elapsed(t0));
            }

            // 3. Pre-decryption fraud check
            if (!fraud.preCheck(packet)) {
                return IngestResponse.invalid(hash, "blocked_route", elapsed(t0));
            }

            // 4. Idempotency
            if (!idempotency.claim(hash)) {
                log.info("[Ingest] {} DUPLICATE from bridge {}", hashShort, bridgeNodeId);
                fraud.recordReplay(packet.getSenderDeviceId(), null, hash);
                broadcaster.broadcast("DUPLICATE", Map.of("packetHash", hash, "bridge", bridgeNodeId));
                return IngestResponse.duplicate(hash, elapsed(t0));
            }

            // 5. Decrypt
            PaymentInstruction instruction;
            try {
                instruction = crypto.decrypt(packet.getCiphertext());
            } catch (Exception e) {
                log.warn("[Ingest] {} decrypt FAILED: {}", hashShort, e.getMessage());
                fraud.recordTampered(packet.getSenderDeviceId(), hash);
                idempotency.release(hash);
                return IngestResponse.invalid(hash, "decryption_failed", elapsed(t0));
            }

            // 6. Freshness
            long ageSec = (Instant.now().toEpochMilli() - instruction.getSignedAt()) / 1000;
            if (ageSec > maxAgeSeconds) {
                fraud.recordStale(hash);
                return IngestResponse.invalid(hash, "stale_packet:age=" + ageSec + "s", elapsed(t0));
            }
            if (ageSec < -clockSkew) {
                return IngestResponse.invalid(hash, "future_dated", elapsed(t0));
            }

            // 7. Fraud assessment
            RiskAssessment risk = fraud.assess(instruction, packet, hash);
            if (risk.isShouldBlock()) {
                log.warn("[Ingest] {} BLOCKED by fraud engine score={}", hashShort, risk.getScore());
                return IngestResponse.invalid(hash,
                        "fraud_blocked:" + String.join(",", risk.getReasons()), elapsed(t0));
            }

            // 8. Settle
            try {
                Transaction tx = settlement.settle(instruction, hash, bridgeNodeId, hopCount, risk);
                return IngestResponse.settled(hash, tx, elapsed(t0));
            } catch (InsufficientFundsException e) {
                return IngestResponse.rejected(hash, "insufficient_funds", elapsed(t0));
            } catch (UnknownAccountException e) {
                return IngestResponse.rejected(hash, e.getMessage(), elapsed(t0));
            } catch (Exception e) {
                log.error("[Ingest] {} settlement transient FAILED, queue for retry: {}",
                        hashShort, e.getMessage());
                idempotency.release(hash);
                if (!isRetry) retry.enqueue(hash, packet, bridgeNodeId, hopCount, e.getMessage());
                return IngestResponse.retrying(hash, e.getMessage(), elapsed(t0));
            }

        } catch (Exception e) {
            log.error("[Ingest] unexpected error: {}", e.getMessage(), e);
            return IngestResponse.invalid(hash, "internal_error", elapsed(t0));
        }
    }

    private long elapsed(long t0) { return System.currentTimeMillis() - t0; }
}
