package com.upimesh.repository;

import com.upimesh.model.entity.Transaction;
import com.upimesh.model.enums.PacketStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByPacketHash(String packetHash);

    Optional<Transaction> findByNonce(String nonce);

    List<Transaction> findTop50ByOrderBySettledAtDesc();

    @Query("SELECT t FROM Transaction t WHERE t.senderVpa = :vpa AND t.settledAt > :since ORDER BY t.settledAt DESC")
    List<Transaction> findRecentBySender(@Param("vpa") String vpa, @Param("since") Instant since);

    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.senderVpa = :vpa AND t.settledAt > :since AND t.status = 'SETTLED'")
    long countRecentBySender(@Param("vpa") String vpa, @Param("since") Instant since);

    long countByStatus(PacketStatus status);

    @Query("SELECT t.status as status, COUNT(t) as count FROM Transaction t GROUP BY t.status")
    List<Object[]> statusBreakdown();

    List<Transaction> findByBridgeNodeIdOrderBySettledAtDesc(String bridgeNodeId, Pageable pageable);
}
