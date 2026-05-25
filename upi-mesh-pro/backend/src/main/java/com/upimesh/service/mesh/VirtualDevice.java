package com.upimesh.service.mesh;

import com.upimesh.model.MeshPacket;
import lombok.Getter;
import lombok.Setter;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-memory representation of a phone in the mesh.
 *
 * Holds an outbox of packets it's currently carrying. A device with
 * hasInternet=true is a "bridge" and may flush its outbox to the backend.
 */
@Getter @Setter
public class VirtualDevice {

    private final String deviceId;
    private final String label;
    private final boolean hasInternet;

    /** Indexed by packetId for O(1) dedup; queue preserves arrival order. */
    private final Map<String, MeshPacket> outbox = new LinkedHashMap<>();
    private final ConcurrentLinkedQueue<String> deliveryAckQueue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean online = new AtomicBoolean(true);

    public VirtualDevice(String deviceId, String label, boolean hasInternet) {
        this.deviceId = deviceId;
        this.label = label == null ? deviceId : label;
        this.hasInternet = hasInternet;
    }

    public synchronized boolean hold(MeshPacket packet) {
        if (outbox.containsKey(packet.getPacketId())) return false;
        outbox.put(packet.getPacketId(), packet);
        return true;
    }

    public synchronized boolean holds(String packetId) {
        return outbox.containsKey(packetId);
    }

    public synchronized List<MeshPacket> snapshot() {
        return new ArrayList<>(outbox.values());
    }

    public synchronized int packetCount() {
        return outbox.size();
    }

    public synchronized void drop(String packetId) {
        outbox.remove(packetId);
    }

    public synchronized void clear() {
        outbox.clear();
    }

    public void enqueueAck(String packetId) {
        deliveryAckQueue.offer(packetId);
    }
}
