package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Self-service "me" endpoints — all routes resolve the actor from the JWT.
 * Mounted under {@code /api/v1/me}.
 */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MeController {

    private final VenueBookingPenaltyService penaltyService;
    private final UserBlacklistService blacklistService;

    /**
     * Get the current user's effective credibility token count.
     */
    @GetMapping("/credibility")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMyCredibility(
            @AuthenticationPrincipal String email
    ) {
        int tokens = penaltyService.getEffectiveCredibilityTokensByEmail(email);
        return ResponseEntity.ok(ApiResponse.ok(
                Map.of(
                        "credibilityTokens", tokens,
                        "maxBlockedTokens", 30   // app.borrow.max-penalty-tokens-block
                ),
                "Credibility tokens retrieved."
        ));
    }

    /**
     * Get the current user's active (not yet restored) penalties.
     */
    @GetMapping("/penalties")
    public ResponseEntity<ApiResponse<List<PenaltyResponse>>> getMyActivePenalties(
            @AuthenticationPrincipal String email
    ) {
        UUID userId = blacklistService.getUserIdByEmail(email);
        List<PenaltyResponse> penalties = penaltyService.getActivePenaltiesByUser(userId);
        return ResponseEntity.ok(ApiResponse.ok(penalties, "Active penalties retrieved."));
    }

    /**
     * Get the current user's blacklist status (always allowed — even blacklisted users
     * should be able to see why they are blocked).
     */
    @GetMapping("/blacklist-status")
    public ResponseEntity<ApiResponse<BlacklistResponse>> getMyBlacklistStatus(
            @AuthenticationPrincipal String email
    ) {
        BlacklistResponse status = blacklistService.getBlacklistStatusByEmail(email);
        if (status == null) {
            // Build a "not blacklisted" stub response
            return ResponseEntity.ok(ApiResponse.ok(
                    BlacklistResponse.builder()
                            .isBlacklisted(false)
                            .isPermanent(false)
                            .reason("")
                            .build(),
                    "You are not blacklisted."
            ));
        }
        return ResponseEntity.ok(ApiResponse.ok(status, "Blacklist status retrieved."));
    }
}
