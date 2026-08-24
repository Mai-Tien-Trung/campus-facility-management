package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.penalty.PenaltyType;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Service for managing venue booking credibility penalties.
 * Each penalty is independent with its own expiry time.
 */
public interface VenueBookingPenaltyService {

    /**
     * Apply a penalty to a user for venue booking misbehavior.
     * Deducts tokens immediately; tokens are restored only after an admin
     * explicitly restores the corresponding penalty.
     */
    void applyPenalty(User user, VenueBooking venueBooking, int tokensToDeduct, String reason, Instant expiresAt);

    /**
     * Apply a penalty for NO_SHOW booking.
     * Convenience method that creates the penalty with appropriate expiry.
     *
     * @param userId       User ID to penalize
     * @param bookingId    Booking ID that was NO_SHOW
     * @param lateMinutes  Number of minutes late (used for penalty calculation)
     */
    void applyNoShowPenalty(UUID userId, Integer bookingId, long lateMinutes);

    /**
     * Get the user's current effective credibility tokens.
     */
    int getEffectiveCredibilityTokens(UUID userId);

    /**
     * Convenience: get the credibility tokens for a user by email.
     * Throws if user not found.
     */
    int getEffectiveCredibilityTokensByEmail(String email);

    /**
     * Restore tokens for penalties whose expires_at has passed.
     *
     * <p><b>Policy change (2026-07-29):</b> this batch method is no longer
     * scheduled. Penalties are now restored only by an admin via
     * {@code AdminPenaltyController.restorePenalty(...)} (one at a time).
     * The {@code expires_at} column survives as advisory metadata only.</p>
     */
    int restoreExpiredPenalties();

    /**
     * List active (not yet restored) penalties for a user.
     */
    List<PenaltyResponse> getActivePenaltiesByUser(UUID userId);

    /**
     * List all penalties (active + restored). Admin only.
     */
    List<PenaltyResponse> getAllPenalties();

    /**
     * Manually restore a single penalty by ID, returning its tokens to the user.
     * Throws if the penalty is already restored.
     */
    PenaltyResponse restorePenaltyById(UUID penaltyId);

    /**
     * Admin manually deducts a set amount of credibility tokens from a user.
     *
     * <p>Used when admin needs to apply a penalty that doesn't correspond to a
     * specific automated event (no-show / not-collected / overdue). The created row has no
     * association with a specific booking or borrow request — only the user is
     * linked. The penalty is created with the given expiration time and follows
     * the same restore rules as auto-generated penalties.</p>
     *
     * <p>Behavior:
     * <ul>
     *   <li>Loads the user — throws {@code ResourceNotFoundException} if not found.</li>
     *   <li>Validates amount > 0 and expiresAt in the future — throws
     *       {@code IllegalArgumentException} otherwise.</li>
     *   <li>For {@code VENUE}: creates a VenueBookingPenalty.</li>
     *   <li>For {@code BORROW}: creates an EquipmentBorrowPenalty via the
     *       borrow penalty service.</li>
     *   <li>Subtracts tokens from the user's credibility (clamped to 0) and
     *       triggers blacklist sync.</li>
     * </ul>
     */
    PenaltyResponse adminDeductPenalty(UUID userId, int tokens, String reason, PenaltyType type, Instant expiresAt);
}
