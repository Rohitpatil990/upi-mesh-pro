package com.upimesh.service;

import com.upimesh.model.MeshPacket;
import com.upimesh.model.PaymentInstruction;
import com.upimesh.model.entity.Account;
import com.upimesh.model.entity.User;
import com.upimesh.repository.AccountRepository;
import com.upimesh.repository.UserRepository;
import com.upimesh.service.crypto.HybridCryptoService;
import com.upimesh.service.crypto.ServerKeyHolder;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.UUID;

@Service
public class DemoService {

    private static final Logger log = LoggerFactory.getLogger(DemoService.class);

    private final AccountRepository accounts;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final HybridCryptoService crypto;
    private final ServerKeyHolder serverKey;

    public DemoService(AccountRepository accounts,
                       UserRepository users,
                       PasswordEncoder encoder,
                       HybridCryptoService crypto,
                       ServerKeyHolder serverKey) {
        this.accounts = accounts;
        this.users = users;
        this.encoder = encoder;
        this.crypto = crypto;
        this.serverKey = serverKey;
    }

    @PostConstruct
    public void seed() {
        if (accounts.count() == 0) {
            accounts.save(new Account("alice@upimesh",  "Alice Sharma", new BigDecimal("10000.00")));
            accounts.save(new Account("bob@upimesh",    "Bob Khan",     new BigDecimal("2500.00")));
            accounts.save(new Account("carol@upimesh",  "Carol Mehta",  new BigDecimal("4500.00")));
            accounts.save(new Account("dave@upimesh",   "Dave Patel",   new BigDecimal("750.00")));
            accounts.save(new Account("merchant@upimesh", "Chai Tapri",  new BigDecimal("0.00")));
            log.info("[Demo] seeded 5 accounts");
        }
        if (users.count() == 0) {
            users.save(User.builder()
                    .username("admin")
                    .passwordHash(encoder.encode("admin123"))
                    .role("ADMIN")
                    .enabled(true)
                    .build());
            users.save(User.builder()
                    .username("viewer")
                    .passwordHash(encoder.encode("viewer123"))
                    .role("USER")
                    .enabled(true)
                    .build());
            log.info("[Demo] seeded admin/viewer users");
        }
    }

    public MeshPacket createPacket(String senderVpa, String receiverVpa,
                                   BigDecimal amount, String pin,
                                   String note, int ttl,
                                   String senderDeviceId) throws Exception {
        PaymentInstruction instr = PaymentInstruction.builder()
                .senderVpa(senderVpa)
                .receiverVpa(receiverVpa)
                .amount(amount)
                .pinHash(sha256Hex(pin))
                .nonce(UUID.randomUUID().toString())
                .signedAt(Instant.now().toEpochMilli())
                .note(note)
                .build();
        String ciphertext = crypto.encrypt(instr, serverKey.getPublicKey());
        return MeshPacket.builder()
                .packetId(UUID.randomUUID().toString())
                .ttl(ttl)
                .createdAt(Instant.now().toEpochMilli())
                .ciphertext(ciphertext)
                .senderDeviceId(senderDeviceId)
                .route(new java.util.ArrayList<>())
                .build();
    }

    private String sha256Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] h = md.digest(input.getBytes());
        StringBuilder hex = new StringBuilder();
        for (byte b : h) hex.append(String.format("%02x", b));
        return hex.toString();
    }
}
