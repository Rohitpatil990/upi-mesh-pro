package com.upimesh.repository;

import com.upimesh.model.entity.Device;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DeviceRepository extends JpaRepository<Device, Long> {

    Optional<Device> findByDeviceId(String deviceId);

    List<Device> findByBlockedFalse();

    List<Device> findByHasInternetTrue();

    @Modifying
    @Query("UPDATE Device d SET d.trustScore = :score, d.blocked = :blocked WHERE d.deviceId = :id")
    int updateTrust(@Param("id") String deviceId,
                    @Param("score") int score,
                    @Param("blocked") boolean blocked);
}
