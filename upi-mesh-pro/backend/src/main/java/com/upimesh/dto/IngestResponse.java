package com.upimesh.dto;

import com.upimesh.model.entity.Transaction;
import com.upimesh.model.enums.PacketStatus;
import com.upimesh.model.enums.RiskLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
@Schema(description = "Result of processing one inbound packet")
public class IngestResponse {

    private PacketStatus outcome;
    private String packetHash;
    private String reason;
    private Long transactionId;
    private Integer riskScore;
    private RiskLevel riskLevel;
    private long latencyMs;

    public static IngestResponse settled(String hash, Transaction tx, long latencyMs) {
        return IngestResponse.builder()
                .outcome(PacketStatus.SETTLED)
                .packetHash(hash)
                .transactionId(tx.getId())
                .riskScore(tx.getRiskScore())
                .riskLevel(tx.getRiskLevel())
                .latencyMs(latencyMs)
                .build();
    }

    public static IngestResponse duplicate(String hash, long latencyMs) {
        return IngestResponse.builder()
                .outcome(PacketStatus.DUPLICATE)
                .packetHash(hash)
                .latencyMs(latencyMs)
                .build();
    }

    public static IngestResponse invalid(String hash, String reason, long latencyMs) {
        return IngestResponse.builder()
                .outcome(PacketStatus.INVALID)
                .packetHash(hash)
                .reason(reason)
                .latencyMs(latencyMs)
                .build();
    }

    public static IngestResponse rejected(String hash, String reason, long latencyMs) {
        return IngestResponse.builder()
                .outcome(PacketStatus.REJECTED)
                .packetHash(hash)
                .reason(reason)
                .latencyMs(latencyMs)
                .build();
    }

    public static IngestResponse retrying(String hash, String reason, long latencyMs) {
        return IngestResponse.builder()
                .outcome(PacketStatus.RETRYING)
                .packetHash(hash)
                .reason(reason)
                .latencyMs(latencyMs)
                .build();
    }
}
