package com.upimesh;

import com.upimesh.dto.IngestResponse;
import com.upimesh.model.MeshPacket;
import com.upimesh.model.entity.Account;
import com.upimesh.model.enums.PacketStatus;
import com.upimesh.repository.AccountRepository;
import com.upimesh.service.BridgeIngestionService;
import com.upimesh.service.DemoService;
import com.upimesh.service.IdempotencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Headline test: three "bridges" deliver the same packet simultaneously.
 * Exactly one must settle. The other two must be DUPLICATE.
 * Sender's balance must change by exactly the amount ONCE.
 */
@SpringBootTest
class IdempotencyConcurrencyTest {

    @Autowired BridgeIngestionService ingestion;
    @Autowired DemoService demo;
    @Autowired AccountRepository accounts;
    @Autowired IdempotencyService idempotency;

    @BeforeEach
    void reset() {
        idempotency.clear();
    }

    @Test
    void singlePacketDeliveredByThreeBridgesSettlesExactlyOnce() throws Exception {
        BigDecimal before = accounts.findById("alice@upimesh").orElseThrow().getBalance();
        BigDecimal amount = new BigDecimal("123.45");

        MeshPacket packet = demo.createPacket("alice@upimesh", "bob@upimesh",
                amount, "1234", "test", 6, "phone-alice");

        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<IngestResponse>> futures = List.of(
                submit(pool, start, packet, "bridge-1"),
                submit(pool, start, packet, "bridge-2"),
                submit(pool, start, packet, "bridge-3")
        );
        start.countDown();

        AtomicInteger settled = new AtomicInteger();
        AtomicInteger duplicates = new AtomicInteger();
        for (var f : futures) {
            IngestResponse r = f.get(5, TimeUnit.SECONDS);
            if (r.getOutcome() == PacketStatus.SETTLED) settled.incrementAndGet();
            else if (r.getOutcome() == PacketStatus.DUPLICATE) duplicates.incrementAndGet();
        }
        pool.shutdown();

        assertThat(settled.get()).isEqualTo(1);
        assertThat(duplicates.get()).isEqualTo(2);

        Account aliceAfter = accounts.findById("alice@upimesh").orElseThrow();
        assertThat(before.subtract(aliceAfter.getBalance())).isEqualByComparingTo(amount);
    }

    @Test
    void tamperedCiphertextIsRejected() throws Exception {
        MeshPacket packet = demo.createPacket("alice@upimesh", "bob@upimesh",
                new BigDecimal("50"), "1234", "x", 6, "phone-alice");
        // Corrupt the ciphertext
        char[] c = packet.getCiphertext().toCharArray();
        c[50] = c[50] == 'A' ? 'B' : 'A';
        packet.setCiphertext(new String(c));

        IngestResponse r = ingestion.ingest(packet, "bridge-1", 0);
        assertThat(r.getOutcome()).isEqualTo(PacketStatus.INVALID);
    }

    private Future<IngestResponse> submit(ExecutorService pool, CountDownLatch start,
                                          MeshPacket packet, String bridgeId) {
        return pool.submit(() -> {
            start.await();
            return ingestion.ingest(packet, bridgeId, 1);
        });
    }
}
