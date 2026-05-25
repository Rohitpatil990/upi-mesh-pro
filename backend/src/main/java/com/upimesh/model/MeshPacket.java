package com.upimesh.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

/**
 * The wire-format mesh packet that hops device-to-device.
 *
 *  - Outer fields are READABLE by intermediates (so the routing layer can
 *    decrement TTL, deduplicate by packetId, follow signatures, etc.)
 *  - `ciphertext` is the hybrid-encrypted PaymentInstruction. Nobody except
 *    the backend (which holds the RSA private key) can decrypt it.
 *  - `signature` is the sender device's Ed25519 / RSA signature over
 *    `packetId || createdAt || sha256(ciphertext)` — proves the originating
 *    device authorised this transmission. Intermediates verify before
 *    relaying to short-circuit obvious garbage.
 *  - `route` is appended-only — each relay node adds its deviceId. Used by
 *    the backend's fraud engine for trust-decay scoring.
 */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MeshPacket {

    private String packetId;
    private int ttl;
    private long createdAt;
    private String ciphertext;
    private String senderDeviceId;          // originator
    private String senderSignature;         // base64 — proves origin
    private String senderPublicKey;         // base64 — needed to verify signature
    @Builder.Default
    private List<String> route = new ArrayList<>();   // hop-by-hop deviceIds

    /** Convenience for routing layer: shallow copy, TTL decremented, route extended. */
    public MeshPacket forwardCopy(String relayDeviceId) {
        List<String> newRoute = new ArrayList<>(this.route);
        newRoute.add(relayDeviceId);
        return MeshPacket.builder()
                .packetId(this.packetId)
                .ttl(this.ttl - 1)
                .createdAt(this.createdAt)
                .ciphertext(this.ciphertext)
                .senderDeviceId(this.senderDeviceId)
                .senderSignature(this.senderSignature)
                .senderPublicKey(this.senderPublicKey)
                .route(newRoute)
                .build();
    }
}
