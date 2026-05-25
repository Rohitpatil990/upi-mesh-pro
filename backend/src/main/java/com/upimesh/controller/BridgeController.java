package com.upimesh.controller;

import com.upimesh.dto.IngestRequest;
import com.upimesh.dto.IngestResponse;
import com.upimesh.service.BridgeIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bridge")
@Tag(name = "Bridge Ingestion", description = "Endpoint used by bridge nodes that have regained internet")
public class BridgeController {

    private final BridgeIngestionService ingestion;
    public BridgeController(BridgeIngestionService ingestion) { this.ingestion = ingestion; }

    @Operation(summary = "Ingest one mesh packet from a bridge node. Idempotent on ciphertext hash.")
    @PostMapping("/ingest")
    public ResponseEntity<IngestResponse> ingest(
            @Valid @RequestBody IngestRequest req,
            @RequestHeader(value = "X-Bridge-Node-Id", required = false, defaultValue = "unknown") String bridgeNodeId,
            @RequestHeader(value = "X-Hop-Count", required = false, defaultValue = "0") int hopCount) {
        IngestResponse out = ingestion.ingest(req.toPacket(), bridgeNodeId, hopCount);
        return ResponseEntity.ok(out);
    }
}
