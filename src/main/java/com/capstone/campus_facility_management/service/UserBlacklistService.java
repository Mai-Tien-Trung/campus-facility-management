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
}
