package com.upimesh.model.entity;

import com.upimesh.model.enums.PacketStatus;
import com.upimesh.model.enums.RiskLevel;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Immutable ledger row for every packet that reaches the settlement engine.
 *
 * Two crucial uniqueness constraints:
 *   - packetHash (SHA-256 of ciphertext): bullet-proof idempotency
 *   - nonce (UUID inside the encrypted payload): per-instruction uniqueness
 *
 * A unique index on packetHash means even if the in-memory idempotency
 * cache is wiped (server restart), the DB rejects the duplicate.
 */
@Entity
@Table(name = "transactions", indexes = {
        @Index(name = "ux_tx_packet_hash", columnList = "packetHash", unique = true),
        @Index(name = "ux_tx_nonce", columnList = "nonce", unique = true),
        @Index(name = "idx_tx_sender_settled_at", columnList = "senderVpa,settledAt"),
        @Index(name = "idx_tx_status", columnList = "status")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** SHA-256 of ciphertext — the idempotency key. */
    @Column(nullable = false, length = 64, unique = true)
    private String packetHash;

    /** UUID nonce extracted from the decrypted payload — replay protection. */
    @Column(nullable = false, length = 64, unique = true)
    private String nonce;

    @Column(nullable = false, length = 80)
    private String senderVpa;

    @Column(nullable = false, length = 80)
    private String receiverVpa;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private Instant signedAt;

    @Column(nullable = false)
    @Builder.Default
    private Instant settledAt = Instant.now();

    /** Bridge node that delivered this packet to the backend. */
    @Column(length = 80)
    private String bridgeNodeId;

    /** Number of hops the packet took through the mesh. */
    @Column
    private Integer hopCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PacketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private RiskLevel riskLevel;

    /** 0-100 risk score from fraud engine. */
    @Column
    private Integer riskScore;

    @Column(length = 255)
    private String rejectionReason;
}
