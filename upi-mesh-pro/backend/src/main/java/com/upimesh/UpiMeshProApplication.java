package com.upimesh;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for UPI Mesh Pro — a production-grade offline-first
 * UPI payment infrastructure simulator featuring:
 *
 *  - Bluetooth/WiFi-Direct style mesh networking (simulated)
 *  - Multi-hop packet forwarding with TTL
 *  - Hybrid encryption (RSA-2048 + AES-256-GCM)
 *  - Digital signatures & replay attack prevention
 *  - Idempotent settlement with optimistic locking
 *  - Intelligent retry engine with exponential backoff
 *  - Real-time fraud detection & device trust scoring
 *  - Dijkstra/BFS based smart route optimization
 *  - WebSocket-driven live visualization dashboard
 *
 *  @author  UPI Mesh Engineering
 *  @version 1.0.0
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class UpiMeshProApplication {

    public static void main(String[] args) {
        SpringApplication.run(UpiMeshProApplication.class, args);
    }
}
