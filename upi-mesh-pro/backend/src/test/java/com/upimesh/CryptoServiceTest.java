package com.upimesh;

import com.upimesh.model.PaymentInstruction;
import com.upimesh.service.crypto.HybridCryptoService;
import com.upimesh.service.crypto.ServerKeyHolder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class CryptoServiceTest {

    @Autowired HybridCryptoService crypto;
    @Autowired ServerKeyHolder serverKey;

    @Test
    void encryptDecryptRoundTrip() throws Exception {
        PaymentInstruction in = PaymentInstruction.builder()
                .senderVpa("a@x").receiverVpa("b@x")
                .amount(new BigDecimal("9.99")).pinHash("hash")
                .nonce(UUID.randomUUID().toString())
                .signedAt(Instant.now().toEpochMilli())
                .build();
        String ct = crypto.encrypt(in, serverKey.getPublicKey());
        PaymentInstruction out = crypto.decrypt(ct);
        assertThat(out.getSenderVpa()).isEqualTo("a@x");
        assertThat(out.getAmount()).isEqualByComparingTo("9.99");
    }

    @Test
    void tamperedCiphertextThrows() throws Exception {
        PaymentInstruction in = PaymentInstruction.builder()
                .senderVpa("a@x").receiverVpa("b@x").amount(BigDecimal.ONE)
                .pinHash("h").nonce("n").signedAt(0).build();
        String ct = crypto.encrypt(in, serverKey.getPublicKey());
        char[] c = ct.toCharArray();
        c[100] = c[100] == 'A' ? 'B' : 'A';
        String bad = new String(c);
        assertThatThrownBy(() -> crypto.decrypt(bad)).isInstanceOf(Exception.class);
    }
}
