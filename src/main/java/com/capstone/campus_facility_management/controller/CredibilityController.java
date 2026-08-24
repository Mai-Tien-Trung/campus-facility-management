package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * User-facing endpoints for the credibility system.
 * A user can read their own credibility/penalties; admins can read any user.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class CredibilityController {

    private final VenueBookingPenaltyService penaltyService;
    private final com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService equipmentBorrowPenaltyService;

    @GetMapping("/{userId}/credibility")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Integer>> getCredibility(
            @PathVariable UUID userId,
            Authentication authentication,
            HttpServletRequest request
    ) {
        ensureOwnerOrAdmin(userId, authentication, request);
        int tokens = penaltyService.getEffectiveCredibilityTokens(userId);
        return ResponseEntity.ok(ApiResponse.ok(tokens, "Credibility tokens retrieved successfully."));
    }

    @GetMapping("/{userId}/penalties")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<PenaltyResponse>>> getActivePenalties(
            @PathVariable UUID userId,
            Authentication authentication,
            HttpServletRequest request
    ) {
        ensureOwnerOrAdmin(userId, authentication, request);
        List<PenaltyResponse> penalties = penaltyService.getActivePenaltiesByUser(userId);
        return ResponseEntity.ok(ApiResponse.ok(penalties, "Active penalties retrieved successfully."));
    }

    /**
     * Get user's equipment borrow penalties (NOT_COLLECTED / OVERDUE violations).
     */
    @GetMapping("/{userId}/penalties/equipment-borrow")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Integer>> getEquipmentBorrowActivePenaltyTokens(
            @PathVariable UUID userId,
            Authentication authentication,
            HttpServletRequest request
    ) {
        ensureOwnerOrAdmin(userId, authentication, request);
        int activeTokens = equipmentBorrowPenaltyService.getActivePenaltyTokens(userId);
        return ResponseEntity.ok(ApiResponse.ok(activeTokens, "Equipment borrow active penalty tokens retrieved."));
    }

    private void ensureOwnerOrAdmin(UUID targetUserId, Authentication authentication, HttpServletRequest request) {
        if (isAdmin(authentication)) return;
        UUID currentUserId = (UUID) request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (currentUserId == null || !currentUserId.equals(targetUserId)) {
            throw new AccessDeniedException("You can only view your own credibility data.");
        }
    }

    private boolean isAdmin(Authentication authentication) {
        if (authentication == null) return false;
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String role = authority.getAuthority();
            if ("ADMIN".equals(role) || "ROLE_ADMIN".equals(role)) return true;
        }
        return false;
    }
}