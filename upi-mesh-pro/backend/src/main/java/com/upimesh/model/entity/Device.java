package com.upimesh.model.entity;

import com.upimesh.model.enums.DeviceRole;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * A device that participates in the mesh.
 *
 * trustScore is mutated by the FraudDetectionEngine:
 *   +1 per successful settlement relayed
 *   -10 per replay attempt
 *   -20 per tampered packet seen
 *   -5 per burst-relay anomaly
 *
 * When trustScore drops below the configured threshold, the device is
 * auto-blocked: any packet originating from or last-relayed-by it is
 * marked INVALID before settlement.
 */
@Entity
@Table(name = "devices", indexes = {
        @Index(name = "ux_device_id", columnList = "deviceId", unique = true),
        @Index(name = "idx_device_trust", columnList = "trustScore")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class Device {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80, unique = true)
    private String deviceId;

    @Column(length = 100)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeviceRole role;

    @Column(nullable = false)
    @Builder.Default
    private boolean hasInternet = false;

    /** 0-100. Starts at 100; auto-block when below threshold. */
    @Column(nullable = false)
    @Builder.Default
    private Integer trustScore = 100;

    @Column(nullable = false)
    @Builder.Default
    private boolean blocked = false;

    @Column
    private Instant lastSeenAt;

    @Column
    @Builder.Default
    private Long packetsRelayed = 0L;

    @Column
    @Builder.Default
    private Long packetsDelivered = 0L;

    /** Average latency (ms) when forwarding packets — used for route optimization. */
    @Column
    @Builder.Default
    private Double avgLatencyMs = 50.0;

    @Column(nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
