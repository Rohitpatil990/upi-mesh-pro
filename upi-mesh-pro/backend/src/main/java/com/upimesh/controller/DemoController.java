package com.upimesh.controller;

import com.upimesh.dto.SendPaymentRequest;
import com.upimesh.model.MeshPacket;
import com.upimesh.service.DemoService;
import com.upimesh.service.crypto.ServerKeyHolder;
import com.upimesh.service.mesh.MeshSimulatorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/demo")
@Tag(name = "Demo", description = "Helpers to drive a single-laptop end-to-end demo")
public class DemoController {

    private final DemoService demo;
    private final MeshSimulatorService mesh;
    private final ServerKeyHolder serverKey;

    public DemoController(DemoService demo, MeshSimulatorService mesh, ServerKeyHolder serverKey) {
        this.demo = demo;
        this.mesh = mesh;
        this.serverKey = serverKey;
    }

    @Operation(summary = "Server's RSA public key (base64). Devices encrypt with this.")
    @GetMapping("/server-key")
    public ResponseEntity<Map<String, String>> serverKey() {
        return ResponseEntity.ok(Map.of("publicKey", serverKey.getPublicKeyBase64()));
    }

    @Operation(summary = "Simulate a sender phone — encrypt instruction and inject into mesh")
    @PostMapping("/send")
    public ResponseEntity<Map<String, Object>> send(@Valid @RequestBody SendPaymentRequest req) throws Exception {
        MeshPacket pkt = demo.createPacket(
                req.getSenderVpa(), req.getReceiverVpa(),
                req.getAmount(), req.getPin(), req.getNote(),
                req.getTtl(), req.getSenderDeviceId());
        mesh.inject(req.getSenderDeviceId(), pkt);
        return ResponseEntity.ok(Map.of(
                "packetId", pkt.getPacketId(),
                "ttl", pkt.getTtl(),
                "injectedAt", pkt.getCreatedAt()
        ));
    }
}
