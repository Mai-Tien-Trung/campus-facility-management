package com.capstone.campus_facility_management.service;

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
     * Deducts tokens immediately; tokens will be restored when penalty expires.
     */
    void applyPenalty(User user, VenueBooking venueBooking, int tokensToDeduct, String reason, Instant expiresAt);

    /**
     * Get the user's current effective credibility tokens.
     */
    int getEffectiveCredibilityTokens(UUID userId);

    /**
     * Restore tokens for all expired penalties.
     * Called by scheduled job.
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
}