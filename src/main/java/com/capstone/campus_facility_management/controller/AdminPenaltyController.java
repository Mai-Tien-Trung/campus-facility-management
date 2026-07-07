package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Admin-only endpoints for managing credibility penalties.
 */
@RestController
@RequestMapping("/api/v1/admin/penalties")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPenaltyController {

    private final VenueBookingPenaltyService penaltyService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<PenaltyResponse>>> getAllPenalties() {
        List<PenaltyResponse> penalties = penaltyService.getAllPenalties();
        return ResponseEntity.ok(ApiResponse.ok(penalties, "All penalties retrieved successfully."));
    }

    /**
     * Get active (not yet restored) penalties for a specific user.
     */
    @GetMapping("/users/{userId}")
    public ResponseEntity<ApiResponse<List<PenaltyResponse>>> getActivePenaltiesByUser(
            @PathVariable("userId") UUID userId
    ) {
        List<PenaltyResponse> penalties = penaltyService.getActivePenaltiesByUser(userId);
        return ResponseEntity.ok(ApiResponse.ok(penalties, "User active penalties retrieved successfully."));
    }

    /**
     * Get the user's effective credibility token count.
     */
    @GetMapping("/users/{userId}/credibility")
    public ResponseEntity<ApiResponse<Integer>> getUserCredibility(@PathVariable("userId") UUID userId) {
        int tokens = penaltyService.getEffectiveCredibilityTokens(userId);
        return ResponseEntity.ok(ApiResponse.ok(tokens, "User credibility tokens retrieved successfully."));
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<ApiResponse<PenaltyResponse>> restorePenalty(@PathVariable("id") UUID id) {
        PenaltyResponse restored = penaltyService.restorePenaltyById(id);
        return ResponseEntity.ok(ApiResponse.ok(restored, "Penalty restored successfully."));
    }
}