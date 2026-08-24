package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.penalty.DeductPenaltyRequest;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    /**
     * Admin manually deducts a set amount of credibility tokens from a user.
     *
     * <p>Used for behavior that doesn't fall under an automated NO_SHOW /
     * NOT_COLLECTED / OVERDUE trigger (e.g., ad-hoc admin judgment). The created penalty
     * row has no association with a specific booking or borrow request — only
     * the user is linked. The penalty is recoverable via the same
     * {@code /{id}/restore} endpoint as auto-generated penalties.</p>
     *
     * <p>Side effects:
     * <ul>
     *   <li>Inserts a row into {@code venue_booking_penalties} or
     *       {@code equipment_borrow_penalties} depending on the type.</li>
     *   <li>Subtracts the amount from {@code user.credibilityTokens} (clamped to 0).</li>
     *   <li>Triggers blacklist sync — if tokens-crossed threshold, user gets auto-blacklisted.</li>
     * </ul>
     */
    @PostMapping("/users/{userId}/deduct")
    public ResponseEntity<ApiResponse<PenaltyResponse>> deductPenalty(
            @PathVariable("userId") UUID userId,
            @Valid @RequestBody DeductPenaltyRequest request
    ) {
        PenaltyResponse penalty = penaltyService.adminDeductPenalty(
                userId,
                request.getTokens(),
                request.getReason(),
                request.getType(),
                request.getExpiresAt()
        );
        return ResponseEntity.ok(ApiResponse.ok(penalty, "Penalty applied successfully."));
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<ApiResponse<PenaltyResponse>> restorePenalty(@PathVariable("id") UUID id) {
        PenaltyResponse restored = penaltyService.restorePenaltyById(id);
        return ResponseEntity.ok(ApiResponse.ok(restored, "Penalty restored successfully."));
    }
}