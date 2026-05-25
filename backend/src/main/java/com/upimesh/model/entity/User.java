package com.upimesh.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Dashboard/admin user. Separate from `Account` (which is a payment account).
 */
@Entity
@Table(name = "users", indexes = {
        @Index(name = "ux_user_username", columnList = "username", unique = true)
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50, unique = true)
    private String username;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String role = "USER";   // USER | ADMIN

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
