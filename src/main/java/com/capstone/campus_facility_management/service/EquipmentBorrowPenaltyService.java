package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.User;

import java.time.Instant;
import java.util.UUID;

/**
 * Service for managing equipment borrow credibility penalties.
 * Prevents users with low credibility from creating new borrow requests.
 */
public interface EquipmentBorrowPenaltyService {

    /**
     * Check if a user can create borrow requests based on their credibility.
     * Throws exception if user has too many active penalty tokens.
     */
    void checkBorrowEligibility(UUID userId);

    /**
     * Apply a penalty for equipment borrow violation (e.g., NOT_COLLECTED).
     * Deducts tokens immediately; tokens will be restored when penalty expires.
     */
    void applyPenalty(User user, BorrowRequest borrowRequest, int tokensToDeduct, String reason, Instant expiresAt);

    /**
     * Apply penalty for NOT_COLLECTED equipment request.
     */
    void applyNotCollectedPenalty(UUID userId, UUID borrowRequestId);

    /**
     * Get the user's current effective credibility tokens.
     */
    int getEffectiveCredibilityTokens(UUID userId);

    /**
     * Get total active penalty tokens for a user.
     */
    int getActivePenaltyTokens(UUID userId);

    /**
     * Restore tokens for all expired penalties.
     * Called by scheduled job.
     */
    int restoreExpiredPenalties();
}
