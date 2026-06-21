package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User extends BaseEntity {

    @Column(length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 10)
    private String role;

    @Column
    private String avatarUrl;

    @Builder.Default
    @Column(nullable = false)
    private boolean isActive = true;

    @Builder.Default
    @Column(nullable = false)
    private boolean mustChangePassword = true;

    @Builder.Default
    @Column(name = "no_show_count", nullable = false)
    private Integer noShowCount = 0;

    @Column(name = "penalty_expires_at")
    private Instant penaltyExpiresAt;
}
