package com.upimesh.service.mesh;

import com.upimesh.model.MeshPacket;
import com.upimesh.model.entity.Device;
import com.upimesh.model.enums.DeviceRole;
import com.upimesh.repository.DeviceRepository;
import com.upimesh.service.fraud.DeviceTrustService;
import com.upimesh.service.routing.RouteOptimizer;
import com.upimesh.service.websocket.MeshEventBroadcaster;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simulates the Bluetooth / WiFi-Direct mesh.
 *
 * In a real deployment, each VirtualDevice would be a phone running a
 * native BLE GATT or WFD service. Here we run them all in-process so the
 * whole flow demos on a single laptop.
 */
@Service
public class MeshSimulatorService {

    private static final Logger log = LoggerFactory.getLogger(MeshSimulatorService.class);

    private final Map<String, VirtualDevice> devices = new ConcurrentHashMap<>();
    private final DeviceRepository deviceRepo;
    private final DeviceTrustService trust;
    private final RouteOptimizer router;
    private final MeshEventBroadcaster broadcaster;
    private final AtomicInteger gossipRound = new AtomicInteger();

    public MeshSimulatorService(DeviceRepository deviceRepo,
                                DeviceTrustService trust,
                                RouteOptimizer router,
                                MeshEventBroadcaster broadcaster) {
        this.deviceRepo = deviceRepo;
        this.trust = trust;
        this.router = router;
        this.broadcaster = broadcaster;
    }

    @PostConstruct
    public void seed() {
        // Default scenario: 1 sender, 3 relays, 2 bridges
        register("phone-alice",   "Alice",   DeviceRole.SENDER,   false);
        register("phone-stranger1","Stranger-1", DeviceRole.RELAY, false);
        register("phone-stranger2","Stranger-2", DeviceRole.RELAY, false);
        register("phone-stranger3","Stranger-3", DeviceRole.RELAY, false);
        register("phone-bridge-1", "Bridge-North", DeviceRole.BRIDGE, true);
        register("phone-bridge-2", "Bridge-South", DeviceRole.BRIDGE, true);
        router.buildFullMesh(new ArrayList<>(devices.keySet()));
        log.info("[Mesh] seeded {} devices, topology fully-connected", devices.size());
    }

    private void register(String id, String label, DeviceRole role, boolean internet) {
        Device d = trust.upsert(id, label, role, internet);
        devices.put(id, new VirtualDevice(id, d.getLabel(), internet));
    }

    public Collection<VirtualDevice> getDevices() { return devices.values(); }
    public VirtualDevice getDevice(String id) { return devices.get(id); }

    public void inject(String senderDeviceId, MeshPacket packet) {
        VirtualDevice sender = devices.get(senderDeviceId);
        if (sender == null) throw new IllegalArgumentException("Unknown device: " + senderDeviceId);
        sender.hold(packet);
        broadcaster.broadcast("PACKET_INJECTED", Map.of(
                "packetId", packet.getPacketId(),
                "device", senderDeviceId,
                "ttl", packet.getTtl()
        ));
        log.info("[Mesh] packet {} injected at {} ttl={}",
                packet.getPacketId().substring(0, 8), senderDeviceId, packet.getTtl());
    }

    /**
     * One gossip round. Each device broadcasts to every adjacent device
     * (per RouteOptimizer topology). TTL decremented per hop.
     *
     * Snapshot is taken before mutation so a packet can't propagate
     * across the whole mesh in one step.
     */
    public GossipResult gossipOnce() {
        int transfers = 0;
        int round = gossipRound.incrementAndGet();
        Map<String, Set<String>> adj = router.snapshot();
        Map<String, List<MeshPacket>> snap = new HashMap<>();
        devices.forEach((id, dev) -> snap.put(id, dev.snapshot()));

        List<Map<String, Object>> animations = new ArrayList<>();
        long t0 = System.currentTimeMillis();

        for (var entry : snap.entrySet()) {
            String src = entry.getKey();
            VirtualDevice srcDev = devices.get(src);
            if (srcDev == null || trust.isBlocked(src)) continue;
            for (MeshPacket pkt : entry.getValue()) {
                if (pkt.getTtl() <= 0) continue;
                Set<String> neighbours = adj.getOrDefault(src, Set.of());
                for (String dst : neighbours) {
                    VirtualDevice dstDev = devices.get(dst);
                    if (dstDev == null) continue;
                    if (trust.isBlocked(dst)) continue;
                    if (dstDev.holds(pkt.getPacketId())) continue;
                    MeshPacket fwd = pkt.forwardCopy(src);
                    dstDev.hold(fwd);
                    transfers++;
                    trust.recordRelay(src, 30 + Math.random() * 40);
                    animations.add(Map.of(
                            "packetId", pkt.getPacketId().substring(0, 8),
                            "from", src,
                            "to", dst,
                            "ttl", fwd.getTtl()
                    ));
                }
            }
        }
        long latency = System.currentTimeMillis() - t0;
        broadcaster.broadcast("GOSSIP_ROUND", Map.of(
                "round", round,
                "transfers", transfers,
                "latencyMs", latency,
                "animations", animations,
                "counts", snapshotCounts()
        ));
        log.info("[Mesh] gossip round={} transfers={} latency={}ms", round, transfers, latency);
        return new GossipResult(round, transfers, snapshotCounts(), animations);
    }

    public List<BridgeUpload> collectBridgeUploads() {
        List<BridgeUpload> out = new ArrayList<>();
        for (VirtualDevice d : devices.values()) {
            if (!d.isHasInternet()) continue;
            if (trust.isBlocked(d.getDeviceId())) continue;
            for (MeshPacket p : d.snapshot()) {
                out.add(new BridgeUpload(d.getDeviceId(), p));
            }
        }
        return out;
    }

    public Map<String, Integer> snapshotCounts() {
        Map<String, Integer> m = new LinkedHashMap<>();
        devices.values().forEach(d -> m.put(d.getDeviceId(), d.packetCount()));
        return m;
    }

    public int getGossipRound() { return gossipRound.get(); }

    public void resetMesh() {
        devices.values().forEach(VirtualDevice::clear);
        gossipRound.set(0);
        broadcaster.broadcast("MESH_RESET", Map.of());
    }

    public record GossipResult(int round, int transfers,
                                Map<String, Integer> counts,
                                List<Map<String, Object>> animations) {}
    public record BridgeUpload(String bridgeNodeId, MeshPacket packet) {}
}
