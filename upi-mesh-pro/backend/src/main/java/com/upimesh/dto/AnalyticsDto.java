package com.upimesh.dto;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class AnalyticsDto {
    private long totalSettled;
    private long totalDuplicates;
    private long totalInvalid;
    private long totalRejected;
    private long retryQueueDepth;
    private long fraudEventsLastHour;
    private BigDecimal totalVolumeSettled;
    private Map<String, Long> statusBreakdown;
    private Map<String, Long> fraudByType;
    private List<TopBridge> topBridges;
    private double avgLatencyMs;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TopBridge {
        private String bridgeNodeId;
        private long packetsDelivered;
        private double avgLatencyMs;
    }
}
