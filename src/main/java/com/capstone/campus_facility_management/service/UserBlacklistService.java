package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.entity.UserBlacklist;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface UserBlacklistService {

    /**
     * Check if a user is currently blacklisted (cannot book venues or borrow equipment).
     * Throws exception if user is blacklisted.
     */
    void checkNotBlacklisted(UUID userId);

    /**
     * Check blacklist với thông báo theo đúng thao tác đang thực hiện để FE có
     * thể giải thích rõ nguyên nhân và hướng dẫn người dùng liên hệ Admin.
     */
    void checkNotBlacklisted(UUID userId, String actionLabel);

    /**
     * Add a user to the blacklist.
     */
    BlacklistResponse blacklistUser(UUID userId, UUID adminId, String reason, OffsetDateTime expiresAt);

    /**
     * Remove a user from the blacklist (unblacklist).
     */
    void unblacklistUser(UUID userId);

    /**
     * Get blacklist status for a user.
     */
    BlacklistResponse getBlacklistStatus(UUID userId);

    /**
     * Convenience: get blacklist status by user email.
     * Returns null when the user has no blacklist record.
     */
    BlacklistResponse getBlacklistStatusByEmail(String email);

    /**
     * Look up a user id by email. Throws if not found.
     */
    UUID getUserIdByEmail(String email);

    /**
     * Get all blacklisted users.
     */
    List<BlacklistResponse> getAllBlacklistedUsers();

    /**
     * Auto-remove expired blacklists.
     */
    int processExpiredBlacklists();

    /**
     * Synchronize blacklist state with a user's credibility after a penalty
     * change. Idempotent — adds the user to the blacklist if credits drop
     * below threshold, removes them (if the row was created by the system
     * and survives) when credits climb back.
     *
     * <p>Policy change (2026-07-29): triggered automatically by
     * {@code VenueBookingPenaltyService.applyPenalty} and
     * {@code restorePenaltyById} so FE/admin no longer need to manually
     * black-list users whose credits drop below the threshold.</p>
     *
     * @param userId the user whose blacklist row may need to be created or removed
     */
    void syncBlacklistOnCredibilityChange(UUID userId);

    /**
     * Send a warning email to a (currently or recently) blacklisted user.
     * Admin-only endpoint triggers this.
     *
     * @param userId         the user to email
     * @param customMessage  required non-blank message from the admin
     * @return the email address it was sent to
     */
    String sendWarningEmail(UUID userId, String customMessage);
}
