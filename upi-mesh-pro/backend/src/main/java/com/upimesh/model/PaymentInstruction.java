package com.upimesh.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.math.BigDecimal;

/**
 * The cleartext payment instruction.
 *
 * Lives ENCRYPTED inside MeshPacket.ciphertext while in transit.
 * The backend decrypts and validates this; intermediates never see it.
 */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PaymentInstruction {

    private String senderVpa;
    private String receiverVpa;
    private BigDecimal amount;
    private String pinHash;             // SHA-256 of the sender's PIN

    /** Random UUID — per-instruction uniqueness for replay detection. */
    private String nonce;

    /** Epoch ms when the sender's device signed the instruction. */
    private long signedAt;

    /** Optional human-readable note (max 100 chars enforced upstream). */
    private String note;
}
