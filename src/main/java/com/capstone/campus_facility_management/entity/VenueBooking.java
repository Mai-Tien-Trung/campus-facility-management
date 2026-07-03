package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;

@Getter
@Setter
@Entity
@Table(name = "venue_bookings")
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class VenueBooking {
    @Id
    @ColumnDefault("nextval('venue_bookings_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id")
    private Venue venue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "start_time")
    private Instant startTime;

    @Column(name = "end_time")
    private Instant endTime;

    @Column(name = "event_name", length = 255)
    private String eventName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 50)
    private VenueBookingStatus status;

    @CreationTimestamp
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "check_in_status", length = 50)
    private VenueCheckInStatus checkInStatus;

    // ─── Late/Early tracking ─────────────────────────────────────────────────
    @Column(name = "is_late_check_in")
    @ColumnDefault("false")
    private Boolean isLateCheckIn = false;

    @Column(name = "late_check_in_minutes")
    @ColumnDefault("0")
    private Integer lateCheckInMinutes = 0;

    @Column(name = "is_early_checkout")
    @ColumnDefault("false")
    private Boolean isEarlyCheckout = false;

    @Column(name = "early_checkout_minutes")
    @ColumnDefault("0")
    private Integer earlyCheckoutMinutes = 0;

    // ─── Penalty tracking ────────────────────────────────────────────────────
    @Column(name = "penalty_applied")
    @ColumnDefault("false")
    private Boolean penaltyApplied = false;

    @Column(name = "penalty_tokens")
    @ColumnDefault("0")
    private Integer penaltyTokens = 0;

    // ─── Edit tracking ───────────────────────────────────────────────────────
    @Column(name = "last_edited_at")
    private Instant lastEditedAt;

    @Column(name = "edit_count")
    @ColumnDefault("0")
    private Integer editCount = 0;
}