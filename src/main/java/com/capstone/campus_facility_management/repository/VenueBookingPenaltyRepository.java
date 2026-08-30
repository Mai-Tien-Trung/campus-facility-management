package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.VenueBookingPenalty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface VenueBookingPenaltyRepository extends JpaRepository<VenueBookingPenalty, UUID> {

    /**
     * Find all active (not yet restored) penalties for a user.
     */
    @Query("""
            SELECT p FROM VenueBookingPenalty p
            WHERE p.user.id = :userId
              AND p.isRestored = false
            ORDER BY p.expiresAt ASC
            """)
    List<VenueBookingPenalty> findActivePenaltiesByUserId(@Param("userId") UUID userId);

    /**
     * Find expired penalties that haven't been restored yet.
     * Used by the scheduler to automatically restore tokens.
     */
    @Query("""
            SELECT p FROM VenueBookingPenalty p
            WHERE p.expiresAt <= :now
              AND p.isRestored = false
            """)
    List<VenueBookingPenalty> findExpiredUnrestoredPenalties(@Param("now") Instant now);

    /**
     * Calculate total active penalty tokens for a user.
     */
    @Query("""
            SELECT COALESCE(SUM(p.tokensDeducted), 0)
            FROM VenueBookingPenalty p
            WHERE p.user.id = :userId
              AND p.isRestored = false
            """)
    Integer sumActivePenaltyTokens(@Param("userId") UUID userId);

    /**
     * Find all penalties (active + restored) ordered by most recent first.
     * Used for admin overview.
     */
    @Query("SELECT p FROM VenueBookingPenalty p ORDER BY p.createdAt DESC")
    List<VenueBookingPenalty> findAllOrderByCreatedAtDesc();

    /**
     * Đã từng phạt no-show cho booking này chưa (kể cả đã restore).
     * Chặn scheduler / 2 instance BE ghi 2 row cùng booking (lost-update → restore vượt 100).
     */
    boolean existsByVenueBooking_Id(Integer bookingId);
}