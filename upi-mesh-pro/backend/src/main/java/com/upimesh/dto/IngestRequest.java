package com.upimesh.dto;

import com.upimesh.model.MeshPacket;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Schema(description = "Inbound request from a bridge node uploading a mesh packet")
public class IngestRequest {

    @NotBlank
    @Schema(example = "550e8400-e29b-41d4-a716-446655440000")
    private String packetId;

    @Min(0) @Max(20)
    private int ttl;

    @Schema(description = "Epoch ms when sender originated the packet")
    private long createdAt;

    @NotBlank
    @Schema(description = "Base64 hybrid-encrypted PaymentInstruction")
    private String ciphertext;

    private String senderDeviceId;
    private String senderSignature;
    private String senderPublicKey;
    private java.util.List<String> route;

    public MeshPacket toPacket() {
        return MeshPacket.builder()
                .packetId(packetId)
                .ttl(ttl)
                .createdAt(createdAt)
                .ciphertext(ciphertext)
                .senderDeviceId(senderDeviceId)
                .senderSignature(senderSignature)
                .senderPublicKey(senderPublicKey)
                .route(route == null ? new java.util.ArrayList<>() : route)
                .build();
    }
}
