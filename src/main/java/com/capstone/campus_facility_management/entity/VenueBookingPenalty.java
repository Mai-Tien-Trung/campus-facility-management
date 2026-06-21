package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Tracks individual credibility penalties for venue booking violations.
 * Each penalty is independent with its own expiry time and token deduction.
 */
@Entity
@Table(name = "venue_booking_penalties")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VenueBookingPenalty extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_booking_id")
    private VenueBooking venueBooking;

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