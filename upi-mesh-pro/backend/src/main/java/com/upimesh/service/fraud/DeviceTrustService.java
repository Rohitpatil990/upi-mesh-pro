package com.upimesh.service.fraud;

import com.upimesh.model.entity.Device;
import com.upimesh.model.enums.DeviceRole;
import com.upimesh.repository.DeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Manages device trust scores. Mutations are concurrency-safe via
 * row-level optimistic locking on Device.
 *
 * Scoring rules (additive deltas, clamped 0..100):
 *   +1   successful relay of a SETTLED packet
 *   -10  replay attempt observed
 *   -20  tampered packet (GCM fail) on a packet it relayed
 *   -5   burst relay anomaly
 *   -30  detected double-spend originator
 *
 * Auto-block fires when score <= threshold.
 */
@Service
public class DeviceTrustService {

    private static final Logger log = LoggerFactory.getLogger(DeviceTrustService.class);

    private final DeviceRepository devices;
    private final int autoBlockThreshold;
    private final int defaultScore;

    public DeviceTrustService(DeviceRepository devices,
                              @Value("${upi.fraud.auto-block-threshold:30}") int autoBlockThreshold,
                              @Value("${upi.fraud.default-trust-score:100}") int defaultScore) {
        this.devices = devices;
        this.autoBlockThreshold = autoBlockThreshold;
        this.defaultScore = defaultScore;
    }

    @Transactional
    public Device upsert(String deviceId, String label, DeviceRole role, boolean hasInternet) {
        return devices.findByDeviceId(deviceId).orElseGet(() -> {
            Device d = Device.builder()
                    .deviceId(deviceId)
                    .label(label == null ? deviceId : label)
                    .role(role)
                    .hasInternet(hasInternet)
                    .trustScore(defaultScore)
                    .blocked(false)
                    .lastSeenAt(Instant.now())
                    .build();
            return devices.save(d);
        });
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(String deviceId) {
        return devices.findByDeviceId(deviceId).map(Device::isBlocked).orElse(false);
    }

    @Transactional
    public int adjust(String deviceId, int delta, String reason) {
        Optional<Device> opt = devices.findByDeviceId(deviceId);
        if (opt.isEmpty()) return -1;
        Device d = opt.get();
        int newScore = Math.max(0, Math.min(100, d.getTrustScore() + delta));
        boolean willBlock = newScore <= autoBlockThreshold;
        d.setTrustScore(newScore);
        d.setBlocked(willBlock);
        d.setLastSeenAt(Instant.now());
        devices.save(d);
        if (willBlock && !d.isBlocked()) {
            log.warn("[Trust] device {} auto-BLOCKED, score={}, reason={}", deviceId, newScore, reason);
        } else {
            log.debug("[Trust] device {} score {} -> {}, delta={}, reason={}",
                    deviceId, d.getTrustScore() - delta, newScore, delta, reason);
        }
        return newScore;
    }

    @Transactional
    public void recordRelay(String deviceId, double latencyMs) {
        devices.findByDeviceId(deviceId).ifPresent(d -> {
            d.setPacketsRelayed(d.getPacketsRelayed() + 1);
            // exponential moving average for latency
            d.setAvgLatencyMs(0.7 * d.getAvgLatencyMs() + 0.3 * latencyMs);
            d.setLastSeenAt(Instant.now());
            devices.save(d);
        });
    }

    @Transactional
    public void recordDelivery(String deviceId) {
        devices.findByDeviceId(deviceId).ifPresent(d -> {
            d.setPacketsDelivered(d.getPacketsDelivered() + 1);
            devices.save(d);
        });
        adjust(deviceId, 1, "successful_delivery");
    }

    @Transactional
    public void unblock(String deviceId) {
        devices.findByDeviceId(deviceId).ifPresent(d -> {
            d.setBlocked(false);
            d.setTrustScore(Math.max(50, d.getTrustScore()));
            devices.save(d);
        });
    }
}
