package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;

import java.time.Instant;
import java.util.UUID;

/**
 * Service for managing venue booking credibility penalties.
 * Each penalty is independent with its own expiry time.
 */
public interface VenueBookingPenaltyService {

    /**
     * Apply a penalty to a user for venue booking misbehavior.
     * Deducts tokens immediately; tokens will be restored when penalty expires.
     *
     * @param user the user to penalize
     * @param venueBooking the booking that caused the penalty (optional, can be null)
     * @param tokensToDeduct number of credibility tokens to deduct
     * @param reason penalty reason (e.g., "No-show at Room A")
     * @param expiresAt when this penalty expires and tokens should be restored
     */
    void applyPenalty(User user, VenueBooking venueBooking, int tokensToDeduct, String reason, Instant expiresAt);

    /**
     * Get the user's current effective credibility tokens.
     * Returns: base credibilityTokens - sum of active (not yet restored) penalties.
     *
     * @param userId the user ID
     * @return current effective token count (can be negative if over-penalized)
     */
    int getEffectiveCredibilityTokens(UUID userId);

    /**
     * Restore tokens for all expired penalties.
     * Called by scheduled job to automatically lift penalties when they expire.
     *
     * @return number of penalties restored
     */
    int restoreExpiredPenalties();
}