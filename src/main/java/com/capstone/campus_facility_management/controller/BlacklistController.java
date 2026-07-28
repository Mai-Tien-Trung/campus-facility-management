package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.blacklist.BlacklistUserRequest;
import com.capstone.campus_facility_management.dto.request.blacklist.WarnBlacklistRequest;
import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Admin endpoints for managing user blacklist.
 */
@RestController
@RequestMapping("/api/v1/admin/blacklist")
@RequiredArgsConstructor
public class BlacklistController {

    private final UserBlacklistService blacklistService;

    /**
     * Get all blacklisted users.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<BlacklistResponse>>> getAllBlacklistedUsers() {
        List<BlacklistResponse> blacklistedUsers = blacklistService.getAllBlacklistedUsers();
        return ResponseEntity.ok(ApiResponse.ok(blacklistedUsers, "Blacklisted users retrieved successfully."));
    }

    /**
     * Add a user to the blacklist.
     */
    @PostMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BlacklistResponse>> blacklistUser(
            @PathVariable UUID userId,
            @Valid @RequestBody BlacklistUserRequest request,
            HttpServletRequest httpRequest
    ) {
        UUID adminId = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        BlacklistResponse response = blacklistService.blacklistUser(userId, adminId, request.getReason(), request.getExpiresAt());
        return ResponseEntity.ok(ApiResponse.ok(response, "User blacklisted successfully."));
    }

    /**
     * Remove a user from the blacklist.
     */
    @DeleteMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> unblacklistUser(@PathVariable UUID userId) {
        blacklistService.unblacklistUser(userId);
        return ResponseEntity.ok(ApiResponse.ok(null, "User unblacklisted successfully."));
    }

    /**
     * Get blacklist status for a specific user.
     */
    @GetMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BlacklistResponse>> getBlacklistStatus(@PathVariable UUID userId) {
        BlacklistResponse response = blacklistService.getBlacklistStatus(userId);
        return ResponseEntity.ok(ApiResponse.ok(response, "Blacklist status retrieved successfully."));
    }

    /**
     * Send a warning email to a blacklisted user.
     *
     * <p>Policy (2026-07-29): when a user's credibility drops below the
     * configured threshold (default 50), they are auto-added to the
     * blacklist. Admins can use this endpoint to send a custom warning
     * email explaining the violation and next steps.</p>
     */
    @PostMapping("/{userId}/warn")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> warnBlacklistedUser(
            @PathVariable UUID userId,
            @Valid @RequestBody WarnBlacklistRequest request
    ) {
        String sentTo = blacklistService.sendWarningEmail(userId, request.getMessage());
        return ResponseEntity.ok(ApiResponse.ok(
                Map.of("sentTo", sentTo),
                "Warning email sent successfully."));
    }
}
