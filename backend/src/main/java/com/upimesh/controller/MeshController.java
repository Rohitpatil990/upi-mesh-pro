package com.upimesh.controller;

import com.upimesh.dto.IngestResponse;
import com.upimesh.dto.MeshStateDto;
import com.upimesh.model.entity.Device;
import com.upimesh.repository.DeviceRepository;
import com.upimesh.service.BridgeIngestionService;
import com.upimesh.service.IdempotencyService;
import com.upimesh.service.mesh.MeshSimulatorService;
import com.upimesh.service.routing.RouteOptimizer;
import com.upimesh.service.routing.RouteOptimizer.RouteResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/mesh")
@Tag(name = "Mesh", description = "Inspect and control the simulated mesh network")
public class MeshController {

    private final MeshSimulatorService mesh;
    private final BridgeIngestionService ingestion;
    private final IdempotencyService idempotency;
    private final RouteOptimizer router;
    private final DeviceRepository deviceRepo;

    public MeshController(MeshSimulatorService mesh,
                          BridgeIngestionService ingestion,
                          IdempotencyService idempotency,
                          RouteOptimizer router,
                          DeviceRepository deviceRepo) {
        this.mesh = mesh;
        this.ingestion = ingestion;
        this.idempotency = idempotency;
        this.router = router;
        this.deviceRepo = deviceRepo;
    }

    @Operation(summary = "Live snapshot of every mesh node + its outbox")
    @GetMapping("/state")
    public ResponseEntity<MeshStateDto> state() {
        Map<String, Integer> counts = mesh.snapshotCounts();
        List<MeshStateDto.DeviceView> views = deviceRepo.findAll().stream()
                .map(d -> MeshStateDto.DeviceView.from(d, counts.getOrDefault(d.getDeviceId(), 0)))
                .collect(Collectors.toList());
        List<MeshStateDto.EdgeView> edges = new ArrayList<>();
        Map<String, Set<String>> adj = router.snapshot();
        Map<String, Device> dm = new HashMap<>();
        deviceRepo.findAll().forEach(d -> dm.put(d.getDeviceId(), d));
        Set<String> seen = new HashSet<>();
        for (var e : adj.entrySet()) {
            for (String to : e.getValue()) {
                String key = e.getKey().compareTo(to) < 0
                        ? e.getKey() + "|" + to
                        : to + "|" + e.getKey();
                if (!seen.add(key)) continue;
                Device d = dm.get(to);
                edges.add(MeshStateDto.EdgeView.builder()
                        .fromDeviceId(e.getKey())
                        .toDeviceId(to)
                        .weight(d == null ? 1.0 : d.getAvgLatencyMs())
                        .reliability(d == null ? 100 : d.getTrustScore())
                        .build());
            }
        }
        return ResponseEntity.ok(MeshStateDto.builder()
                .devices(views)
                .edges(edges)
                .packetCounts(counts)
                .totalPacketsInTransit(counts.values().stream().mapToInt(Integer::intValue).sum())
                .gossipRound(mesh.getGossipRound())
                .build());
    }

    @Operation(summary = "Run one round of gossip across the mesh")
    @PostMapping("/gossip")
    public ResponseEntity<MeshSimulatorService.GossipResult> gossip() {
        return ResponseEntity.ok(mesh.gossipOnce());
    }

    @Operation(summary = "All bridge nodes upload their outboxes to the backend (parallel-safe)")
    @PostMapping("/flush")
    public ResponseEntity<List<IngestResponse>> flush() {
        List<IngestResponse> results = new ArrayList<>();
        for (MeshSimulatorService.BridgeUpload up : mesh.collectBridgeUploads()) {
            results.add(ingestion.ingest(up.packet(), up.bridgeNodeId(),
                    up.packet().getRoute() == null ? 0 : up.packet().getRoute().size()));
        }
        return ResponseEntity.ok(results);
    }

    @Operation(summary = "Reset the entire mesh — clear outboxes + idempotency cache")
    @PostMapping("/reset")
    public ResponseEntity<Map<String, Object>> reset() {
        mesh.resetMesh();
        idempotency.clear();
        return ResponseEntity.ok(Map.of("status", "reset"));
    }

    @Operation(summary = "Compute the best route from a source device to a bridge")
    @GetMapping("/route/{sourceId}")
    public ResponseEntity<RouteResult> route(@PathVariable String sourceId) {
        return ResponseEntity.ok(router.routeToBridge(sourceId));
    }
}
