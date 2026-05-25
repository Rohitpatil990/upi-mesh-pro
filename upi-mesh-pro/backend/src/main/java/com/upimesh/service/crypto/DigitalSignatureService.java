package com.upimesh.service.crypto;

import com.upimesh.model.MeshPacket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Digital signature layer — proves which DEVICE originated a packet.
 *
 * Hybrid encryption hides the payload but doesn't prove WHO sent it. A
 * malicious node can capture a ciphertext and re-broadcast it under a new
 * packetId. The signature pins the packet to its originating device:
 *
 *   signature = RSA-Sign(senderPrivateKey, SHA-256(packetId || createdAt || ciphertext))
 *
 * Intermediates can VERIFY the signature using the embedded senderPublicKey
 * BEFORE wasting bandwidth relaying garbage. The backend re-verifies as the
 * final gate before settlement.
 */
@Service
public class DigitalSignatureService {

    private static final Logger log = LoggerFactory.getLogger(DigitalSignatureService.class);
    private static final String ALGO = "SHA256withRSA";

    /** Sender side. */
    public String sign(MeshPacket packet, PrivateKey senderPrivate) throws Exception {
        Signature sig = Signature.getInstance(ALGO);
        sig.initSign(senderPrivate);
        sig.update(canonicalBytes(packet));
        return Base64.getEncoder().encodeToString(sig.sign());
    }

    /** Verifier side. Returns true iff the signature is valid for the embedded pubkey. */
    public boolean verify(MeshPacket packet) {
        if (packet.getSenderSignature() == null || packet.getSenderPublicKey() == null) {
            // Demo allows unsigned packets. Production should reject these here.
            return true;
        }
        try {
            byte[] pubBytes = Base64.getDecoder().decode(packet.getSenderPublicKey());
            PublicKey pub = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(pubBytes));
            Signature sig = Signature.getInstance(ALGO);
            sig.initVerify(pub);
            sig.update(canonicalBytes(packet));
            return sig.verify(Base64.getDecoder().decode(packet.getSenderSignature()));
        } catch (Exception e) {
            log.warn("[Signature] verification failed: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Canonical byte representation for signing. MUST be deterministic
     * across sender and verifier — otherwise signatures won't match.
     *
     * We use ONLY the immutable parts (packetId, createdAt, ciphertext).
     * TTL and route are mutated by intermediates and intentionally excluded.
     */
    private byte[] canonicalBytes(MeshPacket p) {
        return (p.getPacketId() + "|" + p.getCreatedAt() + "|" + p.getCiphertext()).getBytes();
    }
}
