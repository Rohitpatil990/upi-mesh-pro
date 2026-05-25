package com.upimesh.service.crypto;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

/**
 * Holds the BACKEND'S RSA keypair.
 *
 * Sender phones encrypt PaymentInstruction with our PUBLIC key (cached
 * during a prior online session). Only the backend (private key holder)
 * can decrypt.
 *
 * In production this private key NEVER lives in process memory like this.
 * It lives in an HSM (AWS CloudHSM / Azure Dedicated HSM) or a KMS
 * (AWS KMS, GCP KMS, HashiCorp Vault). Decryption is done via API call
 * and the private key never leaves the appliance.
 */
@Component
public class ServerKeyHolder {

    private static final Logger log = LoggerFactory.getLogger(ServerKeyHolder.class);
    private KeyPair keyPair;

    @PostConstruct
    public void init() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        this.keyPair = gen.generateKeyPair();
        log.info("[ServerKeyHolder] RSA-2048 keypair generated. Public key fingerprint: {}",
                getPublicKeyBase64().substring(0, 32) + "...");
    }

    public PublicKey getPublicKey() { return keyPair.getPublic(); }
    public PrivateKey getPrivateKey() { return keyPair.getPrivate(); }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
    }
}
