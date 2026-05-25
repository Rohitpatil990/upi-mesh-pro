package com.upimesh.repository;

import com.upimesh.model.entity.FraudEvent;
import com.upimesh.model.enums.FraudEventType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface FraudEventRepository extends JpaRepository<FraudEvent, Long> {

    List<FraudEvent> findTop50ByOrderByCreatedAtDesc();

    List<FraudEvent> findByDeviceIdOrderByCreatedAtDesc(String deviceId, Pageable pageable);

    @Query("SELECT f.eventType as type, COUNT(f) as cnt FROM FraudEvent f WHERE f.createdAt > :since GROUP BY f.eventType")
    List<Object[]> countByTypeSince(@Param("since") Instant since);

    long countByEventType(FraudEventType type);
}
