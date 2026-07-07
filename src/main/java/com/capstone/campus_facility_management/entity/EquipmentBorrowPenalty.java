package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Tracks credibility penalties for equipment borrow violations (NOT_COLLECTED, late return, damage, etc.).
 */
@Entity
@Table(name = "equipment_borrow_penalties")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentBorrowPenalty extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_request_id")
    private BorrowRequest borrowRequest;

    @Column(name = "tokens_deducted", nullable = false)
    private Integer tokensDeducted;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Builder.Default
    @Column(name = "is_restored", nullable = false)
    private Boolean isRestored = false;

    @Column(name = "restored_at")
    private Instant restoredAt;
}
