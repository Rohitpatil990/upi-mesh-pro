package com.upimesh.model.entity;

import com.upimesh.model.enums.PacketStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Durable queue row for packets that need recovery — either they failed to
 * settle (transient DB error, network partition) or a bridge picked them up
 * but couldn't reach the backend.
 *
 * The RetryEngine scans this table on a fixed interval, evaluating
 * `nextAttemptAt` against `Instant.now()`. Exponential backoff with jitter
 * keeps the load smooth.
 */
@Entity
@Table(name = "retry_queue", indexes = {
        @Index(name = "idx_retry_next_attempt", columnList = "nextAttemptAt"),
        @Index(name = "idx_retry_status", columnList = "status"),
        @Index(name = "ux_retry_packet_hash", columnList = "packetHash", unique = true)
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class RetryQueueItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64, unique = true)
    private String packetHash;

    @Column(nullable = false, length = 80)
    private String packetId;

    /** Base64 ciphertext — re-attempted as-is. */
    @Lob
    @Column(nullable = false)
    private String ciphertext;

    @Column(length = 80)
    private String bridgeNodeId;

    @Column
    private Integer hopCount;

    @Column(nullable = false)
    @Builder.Default
    private Integer attempts = 0;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    @Column
    private Instant lastAttemptAt;

    @Column(length = 500)
    private String lastError;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private PacketStatus status = PacketStatus.RETRYING;

    @Column(nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Version
    private Long version;
}
