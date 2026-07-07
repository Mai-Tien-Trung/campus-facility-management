package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "booking_extension_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingExtensionRequest extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private VenueBooking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * Snapshot of {@code booking.endTime} at the moment the request was submitted.
     * Stored here so the audit row stays accurate even after the booking's
     * {@code endTime} is mutated on approval.
     */
    @Column(name = "original_end_time", nullable = false)
    private Instant originalEndTime;

    @Column(name = "new_end_time", nullable = false)
    private OffsetDateTime newEndTime;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private ExtensionStatus status = ExtensionStatus.PENDING;

    /**
     * Timestamp at which the admin made the decision. {@code null} while still PENDING.
     */
    @Column(name = "decided_at")
    private Instant decidedAt;

    /**
     * Admin user id who approved / rejected this request. {@code null} while still PENDING.
     */
    @Column(name = "decided_by")
    private UUID decidedBy;

    /**
     * Free-form note / reason the admin provided when deciding.
     */
    @Column(name = "admin_note", length = 500)
    private String adminNote;

    public enum ExtensionStatus {
        PENDING,
        APPROVED,
        REJECTED
    }
}
