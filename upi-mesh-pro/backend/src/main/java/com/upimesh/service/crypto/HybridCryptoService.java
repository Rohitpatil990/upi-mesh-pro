package com.upimesh.service.crypto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.upimesh.model.PaymentInstruction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;

/**
 * Hybrid encryption — same pattern as TLS, PGP, Signal.
 *
 * Why hybrid? RSA can only encrypt ~245 bytes (for a 2048-bit key). Our
 * PaymentInstruction can be larger. The standard fix:
 *
 *   1. Generate a fresh AES-256 key for THIS packet.
 *   2. AES-256-GCM-encrypt the payload (fast + authenticated).
 *   3. RSA-OAEP-encrypt JUST the AES key with the server's public key.
 *   4. Concatenate: [encKey(256B)][IV(12B)][ciphertext+tag].
 *
 * AES-GCM gives us AUTHENTICATED encryption: any single-bit tamper with the
 * ciphertext makes decryption throw — tampering is undetectable to the
 * attacker but unmistakable to the backend.
 *
 * Thread-safe: Cipher instances are created per-call.
 */
@Service
public class HybridCryptoService {

    private static final String RSA_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
    private static final String AES_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int AES_KEY_BITS = 256;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int RSA_ENCRYPTED_KEY_BYTES = 256;   // for 2048-bit RSA

    private final SecureRandom rng = new SecureRandom();
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    private ServerKeyHolder serverKey;

    /** Sender-side: encrypt a PaymentInstruction for the backend. */
    public String encrypt(PaymentInstruction instruction, PublicKey serverPublicKey) throws Exception {
        byte[] plaintext = json.writeValueAsBytes(instruction);

        // 1. One-time AES key per packet
        KeyGenerator kg = KeyGenerator.getInstance("AES");
        kg.init(AES_KEY_BITS);
        SecretKey aesKey = kg.generateKey();

        // 2. AES-GCM encrypt payload
        byte[] iv = new byte[GCM_IV_BYTES];
        rng.nextBytes(iv);
        Cipher aes = Cipher.getInstance(AES_TRANSFORMATION);
        aes.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] aesCt = aes.doFinal(plaintext);

        // 3. RSA-OAEP encrypt AES key
        Cipher rsa = Cipher.getInstance(RSA_TRANSFORMATION);
        OAEPParameterSpec oaep = new OAEPParameterSpec("SHA-256", "MGF1",
                MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
        rsa.init(Cipher.ENCRYPT_MODE, serverPublicKey, oaep);
        byte[] encKey = rsa.doFinal(aesKey.getEncoded());

        ByteBuffer buf = ByteBuffer.allocate(encKey.length + iv.length + aesCt.length);
        buf.put(encKey).put(iv).put(aesCt);
        return Base64.getEncoder().encodeToString(buf.array());
    }

    /** Backend-side: decrypt. Throws on any tampering. */
    public PaymentInstruction decrypt(String base64Ciphertext) throws Exception {
        byte[] all = Base64.getDecoder().decode(base64Ciphertext);
        if (all.length < RSA_ENCRYPTED_KEY_BYTES + GCM_IV_BYTES + GCM_TAG_BITS / 8) {
            throw new IllegalArgumentException("Ciphertext too short");
        }
        byte[] encKey = new byte[RSA_ENCRYPTED_KEY_BYTES];
        byte[] iv = new byte[GCM_IV_BYTES];
        byte[] aesCt = new byte[all.length - RSA_ENCRYPTED_KEY_BYTES - GCM_IV_BYTES];
        ByteBuffer buf = ByteBuffer.wrap(all);
        buf.get(encKey); buf.get(iv); buf.get(aesCt);

        Cipher rsa = Cipher.getInstance(RSA_TRANSFORMATION);
        OAEPParameterSpec oaep = new OAEPParameterSpec("SHA-256", "MGF1",
                MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
        rsa.init(Cipher.DECRYPT_MODE, serverKey.getPrivateKey(), oaep);
        byte[] aesKeyBytes = rsa.doFinal(encKey);
        SecretKey aesKey = new SecretKeySpec(aesKeyBytes, "AES");

        Cipher aes = Cipher.getInstance(AES_TRANSFORMATION);
        aes.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] plaintext = aes.doFinal(aesCt);

        return json.readValue(plaintext, PaymentInstruction.class);
    }

    /**
     * SHA-256(ciphertext) — the idempotency key.
     *
     * Why ciphertext and not packetId or cleartext?
     *   - packetId can be rewritten by a malicious intermediate.
     *   - cleartext requires decryption first — we want to dedupe BEFORE
     *     spending CPU on RSA.
     *   - The ciphertext is authenticated by GCM, so a tamper would change
     *     the hash AND fail decrypt. Two legitimate copies of the same
     *     packet have byte-identical ciphertext (deterministic given
     *     identical AES key + IV + plaintext, which holds for replicas).
     */
    public String hashCiphertext(String base64Ciphertext) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] h = sha.digest(base64Ciphertext.getBytes());
        StringBuilder hex = new StringBuilder();
        for (byte b : h) hex.append(String.format("%02x", b));
        return hex.toString();
    }
}
