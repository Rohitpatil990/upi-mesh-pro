package com.upimesh.repository;

import com.upimesh.model.entity.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, String> {

    /**
     * Pessimistic-locking lookup for the settlement engine.
     * SELECT ... FOR UPDATE prevents lost updates if optimistic locking
     * is bypassed (e.g. read-modify-write across transactions).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.vpa = :vpa")
    Optional<Account> findByVpaForUpdate(@Param("vpa") String vpa);
}
