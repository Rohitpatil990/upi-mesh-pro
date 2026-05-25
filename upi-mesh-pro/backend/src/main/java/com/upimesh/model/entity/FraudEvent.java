package com.upimesh.model.entity;

import com.upimesh.model.enums.FraudEventType;
import com.upimesh.model.enums.RiskLevel;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "fraud_events", indexes = {
        @Index(name = "idx_fraud_device", columnList = "deviceId"),
        @Index(name = "idx_fraud_created", columnList = "createdAt"),
        @Index(name = "idx_fraud_type", columnList = "eventType")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class FraudEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FraudEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RiskLevel severity;

    @Column(length = 80)
    private String deviceId;

    @Column(length = 80)
    private String senderVpa;

    @Column(length = 64)
    private String packetHash;

    @Column(length = 500)
    private String details;

    @Column
    private Integer riskScoreImpact;

    @Column(nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
