package com.upimesh.service.routing;

import com.upimesh.exception.DomainExceptions.RouteNotFoundException;
import com.upimesh.model.entity.Device;
import com.upimesh.repository.DeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Smart route optimizer for the mesh.
 *
 * Models the mesh as a weighted directed graph where:
 *   - nodes = devices
 *   - edges = "in radio range" connections (simulated)
 *   - edge weight = α * latencyMs + (1-α) * (100 - trustScore)
 *
 * Supports:
 *   - Dijkstra (shortest weighted path)
 *   - BFS (fewest hops)
 *   - Reliability-first (max-min trust score along path)
 *
 * Failed/blocked nodes are excluded from the graph so paths route around them.
 */
@Service
public class RouteOptimizer {

    private static final Logger log = LoggerFactory.getLogger(RouteOptimizer.class);

    private final DeviceRepository deviceRepo;

    @Value("${upi.routing.strategy:DIJKSTRA}")
    private String strategy;

    @Value("${upi.routing.reliability-weight:0.6}")
    private double reliabilityWeight;

    /** In-memory adjacency. In production this would derive from BLE scan results. */
    private final Map<String, Set<String>> adjacency = new HashMap<>();

    public RouteOptimizer(DeviceRepository deviceRepo) {
        this.deviceRepo = deviceRepo;
    }

    /** Declare that two devices can hear each other. */
    public synchronized void connect(String a, String b) {
        adjacency.computeIfAbsent(a, k -> new HashSet<>()).add(b);
        adjacency.computeIfAbsent(b, k -> new HashSet<>()).add(a);
    }

    public synchronized void disconnect(String a, String b) {
        adjacency.getOrDefault(a, Set.of()).remove(b);
        adjacency.getOrDefault(b, Set.of()).remove(a);
    }

    public synchronized void clearTopology() { adjacency.clear(); }

    /** Auto-build a fully-connected topology for demo seeding. */
    public synchronized void buildFullMesh(List<String> deviceIds) {
        clearTopology();
        for (String a : deviceIds)
            for (String b : deviceIds)
                if (!a.equals(b)) adjacency.computeIfAbsent(a, k -> new HashSet<>()).add(b);
    }

    public synchronized Map<String, Set<String>> snapshot() {
        Map<String, Set<String>> copy = new HashMap<>();
        adjacency.forEach((k, v) -> copy.put(k, new HashSet<>(v)));
        return copy;
    }

    /**
     * Compute best path from sourceId to any bridge (hasInternet=true).
     */
    public RouteResult routeToBridge(String sourceId) {
        List<Device> bridges = deviceRepo.findByHasInternetTrue();
        if (bridges.isEmpty()) throw new RouteNotFoundException("No bridge nodes available");

        RouteResult best = null;
        for (Device b : bridges) {
            if (b.isBlocked()) continue;
            try {
                RouteResult r = route(sourceId, b.getDeviceId());
                if (best == null || r.cost < best.cost) best = r;
            } catch (RouteNotFoundException ignored) {}
        }
        if (best == null) throw new RouteNotFoundException("No reachable bridge from " + sourceId);
        return best;
    }

    public RouteResult route(String src, String dst) {
        return switch (strategy.toUpperCase()) {
            case "BFS" -> bfs(src, dst);
            case "RELIABILITY_FIRST" -> reliabilityFirst(src, dst);
            default -> dijkstra(src, dst);
        };
    }

    // ------------------------------------------------------------------
    //  Dijkstra
    // ------------------------------------------------------------------
    private RouteResult dijkstra(String src, String dst) {
        Map<String, Device> deviceMap = new HashMap<>();
        deviceRepo.findAll().forEach(d -> deviceMap.put(d.getDeviceId(), d));

        Map<String, Double> dist = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        PriorityQueue<String> pq = new PriorityQueue<>(Comparator.comparingDouble(dist::get));

        for (String n : adjacency.keySet()) dist.put(n, Double.POSITIVE_INFINITY);
        dist.put(src, 0.0);
        pq.add(src);

        while (!pq.isEmpty()) {
            String u = pq.poll();
            if (u.equals(dst)) break;
            for (String v : adjacency.getOrDefault(u, Set.of())) {
                Device dv = deviceMap.get(v);
                if (dv == null || dv.isBlocked()) continue;
                double w = edgeWeight(dv);
                double nd = dist.get(u) + w;
                if (nd < dist.getOrDefault(v, Double.POSITIVE_INFINITY)) {
                    dist.put(v, nd);
                    prev.put(v, u);
                    pq.remove(v);
                    pq.add(v);
                }
            }
        }
        return reconstruct(src, dst, prev, dist.getOrDefault(dst, Double.POSITIVE_INFINITY), "DIJKSTRA");
    }

    // ------------------------------------------------------------------
    //  BFS — minimum hops
    // ------------------------------------------------------------------
    private RouteResult bfs(String src, String dst) {
        Map<String, String> prev = new HashMap<>();
        Queue<String> q = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        q.add(src); visited.add(src);
        while (!q.isEmpty()) {
            String u = q.poll();
            if (u.equals(dst)) break;
            for (String v : adjacency.getOrDefault(u, Set.of())) {
                if (visited.add(v)) {
                    prev.put(v, u);
                    q.add(v);
                }
            }
        }
        return reconstruct(src, dst, prev, prev.containsKey(dst) ? pathLength(prev, dst) : Double.POSITIVE_INFINITY, "BFS");
    }

    // ------------------------------------------------------------------
    //  Reliability-first — maximize MIN trust along path
    // ------------------------------------------------------------------
    private RouteResult reliabilityFirst(String src, String dst) {
        Map<String, Device> deviceMap = new HashMap<>();
        deviceRepo.findAll().forEach(d -> deviceMap.put(d.getDeviceId(), d));

        Map<String, Integer> bestMin = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        PriorityQueue<String> pq = new PriorityQueue<>(Comparator.comparingInt(n -> -bestMin.getOrDefault(n, 0)));

        bestMin.put(src, Integer.MAX_VALUE);
        pq.add(src);
        while (!pq.isEmpty()) {
            String u = pq.poll();
            if (u.equals(dst)) break;
            int curMin = bestMin.get(u);
            for (String v : adjacency.getOrDefault(u, Set.of())) {
                Device dv = deviceMap.get(v);
                if (dv == null || dv.isBlocked()) continue;
                int newMin = Math.min(curMin, dv.getTrustScore());
                if (newMin > bestMin.getOrDefault(v, -1)) {
                    bestMin.put(v, newMin);
                    prev.put(v, u);
                    pq.remove(v);
                    pq.add(v);
                }
            }
        }
        double cost = bestMin.containsKey(dst) ? (100 - bestMin.get(dst)) : Double.POSITIVE_INFINITY;
        return reconstruct(src, dst, prev, cost, "RELIABILITY_FIRST");
    }

    // ------------------------------------------------------------------
    private double edgeWeight(Device d) {
        return reliabilityWeight * (100.0 - d.getTrustScore()) + (1.0 - reliabilityWeight) * d.getAvgLatencyMs();
    }

    private double pathLength(Map<String, String> prev, String dst) {
        int hops = 0;
        for (String n = dst; n != null && prev.containsKey(n); n = prev.get(n)) hops++;
        return hops;
    }

    private RouteResult reconstruct(String src, String dst, Map<String, String> prev,
                                    double cost, String algo) {
        if (Double.isInfinite(cost)) {
            throw new RouteNotFoundException("No path from " + src + " to " + dst);
        }
        LinkedList<String> path = new LinkedList<>();
        String n = dst;
        path.addFirst(n);
        while (prev.containsKey(n)) {
            n = prev.get(n);
            path.addFirst(n);
        }
        if (!path.getFirst().equals(src)) {
            throw new RouteNotFoundException("Broken path reconstruction from " + src);
        }
        return new RouteResult(path, cost, algo);
    }

    public record RouteResult(List<String> path, double cost, String algorithm) {}
}
