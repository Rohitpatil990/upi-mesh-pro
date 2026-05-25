package com.upimesh.repository;

import com.upimesh.model.entity.RetryQueueItem;
import com.upimesh.model.enums.PacketStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RetryQueueRepository extends JpaRepository<RetryQueueItem, Long> {

    Optional<RetryQueueItem> findByPacketHash(String packetHash);

    @Query("""
           SELECT r FROM RetryQueueItem r
           WHERE r.status = 'RETRYING' AND r.nextAttemptAt <= :now
           ORDER BY r.nextAttemptAt ASC
           """)
    List<RetryQueueItem> findDueForRetry(@Param("now") Instant now, Pageable pageable);

    long countByStatus(PacketStatus status);

    List<RetryQueueItem> findTop20ByOrderByCreatedAtDesc();
}
