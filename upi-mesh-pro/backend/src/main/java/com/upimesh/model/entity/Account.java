package com.upimesh.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A user's UPI account.
 *
 * @Version provides optimistic locking — if two threads concurrently mutate
 * the same account (which the idempotency layer should normally prevent),
 * the second commit fails with OptimisticLockException rather than corrupting
 * the balance. Defense in depth.
 */
@Entity
@Table(name = "accounts", indexes = {
        @Index(name = "idx_acc_vpa", columnList = "vpa", unique = true)
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class Account {

    @Id
    @Column(name = "vpa", nullable = false, length = 80)
    private String vpa;             // virtual payment address, e.g. "alice@upimesh"

    @Column(nullable = false, length = 100)
    private String displayName;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal balance;

    /** Daily transfer limit; for risk scoring. */
    @Column(precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal dailyLimit = new BigDecimal("100000.00");

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Version
    private Long version;

    @Column(nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column
    private Instant updatedAt;

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Account(String vpa, String displayName, BigDecimal balance) {
        this.vpa = vpa;
        this.displayName = displayName;
        this.balance = balance;
        this.dailyLimit = new BigDecimal("100000.00");
        this.active = true;
        this.createdAt = Instant.now();
    }
}
