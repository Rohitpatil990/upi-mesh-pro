package com.upimesh.dto;

import com.upimesh.model.entity.Device;
import lombok.*;

import java.util.List;
import java.util.Map;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class MeshStateDto {
    private List<DeviceView> devices;
    private List<EdgeView> edges;
    private Map<String, Integer> packetCounts;
    private int totalPacketsInTransit;
    private int gossipRound;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class DeviceView {
        private String deviceId;
        private String label;
        private String role;
        private boolean hasInternet;
        private int trustScore;
        private boolean blocked;
        private int packetsHeld;
        private double avgLatencyMs;

        public static DeviceView from(Device d, int held) {
            return DeviceView.builder()
                    .deviceId(d.getDeviceId())
                    .label(d.getLabel())
                    .role(d.getRole().name())
                    .hasInternet(d.isHasInternet())
                    .trustScore(d.getTrustScore())
                    .blocked(d.isBlocked())
                    .packetsHeld(held)
                    .avgLatencyMs(d.getAvgLatencyMs())
                    .build();
        }
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class EdgeView {
        private String fromDeviceId;
        private String toDeviceId;
        private double weight;
        private double reliability;
    }
}
