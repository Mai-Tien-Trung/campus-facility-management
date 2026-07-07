package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Admin endpoints for managing booking extension requests.
 */
@RestController
@RequestMapping("/api/v1/admin/extensions")
@RequiredArgsConstructor
public class AdminExtensionController {

    private final BookingExtensionService bookingExtensionService;

    /**
     * Get all pending extension requests.
     */
    @GetMapping("/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> getPendingExtensions() {
        List<ExtensionRequestResponse> pending = bookingExtensionService.getPendingExtensionRequests();
        return ResponseEntity.ok(ApiResponse.ok(pending, "Pending extension requests retrieved."));
    }

    /**
     * Get extension history (approved + rejected), most recent first.
     * Optional filter by status (APPROVED, REJECTED, PENDING).
     */
    @GetMapping("/history")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> getExtensionHistory(
            @RequestParam(required = false) com.capstone.campus_facility_management.entity.BookingExtensionRequest.ExtensionStatus status
    ) {
        List<ExtensionRequestResponse> history = bookingExtensionService.getExtensionHistory(status);
        return ResponseEntity.ok(ApiResponse.ok(history, "Extension history retrieved."));
    }

    /**
     * Get all extension decisions made by a specific admin.
     * Useful for "who-decided-what" auditing and per-admin performance reports.
     * Optional status filter (APPROVED, REJECTED).
     */
    @GetMapping("/decisions/by-admin/{adminId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> getDecisionsByAdmin(
            @PathVariable UUID adminId,
            @RequestParam(required = false) com.capstone.campus_facility_management.entity.BookingExtensionRequest.ExtensionStatus status
    ) {
        List<ExtensionRequestResponse> decisions = bookingExtensionService.getDecisionsByAdmin(adminId, status);
        return ResponseEntity.ok(ApiResponse.ok(decisions, "Decisions by admin retrieved."));
    }

    /**
     * Convenience: get all extension decisions made by the currently-authenticated admin.
     * Frontend can use this for a "My decisions" tab.
     */
    @GetMapping("/decisions/me")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> getMyDecisions(
            @RequestParam(required = false) com.capstone.campus_facility_management.entity.BookingExtensionRequest.ExtensionStatus status,
            HttpServletRequest request
    ) {
        UUID adminId = (UUID) request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        List<ExtensionRequestResponse> decisions = bookingExtensionService.getDecisionsByAdmin(adminId, status);
        return ResponseEntity.ok(ApiResponse.ok(decisions, "My decisions retrieved."));
    }

    /**
     * Approve an extension request.
     */
    @PostMapping("/{extensionId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ExtensionRequestResponse>> approveExtension(
            @PathVariable UUID extensionId,
            @Valid @RequestBody ExtensionDecisionDto decision,
            HttpServletRequest request
    ) {
        UUID adminId = (UUID) request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        ExtensionRequestResponse response = bookingExtensionService
                .processExtensionRequest(extensionId, adminId, true, decision);
        return ResponseEntity.ok(ApiResponse.ok(response, "Extension request approved."));
    }

    /**
     * Reject an extension request.
     */
    @PostMapping("/{extensionId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ExtensionRequestResponse>> rejectExtension(
            @PathVariable UUID extensionId,
            @Valid @RequestBody ExtensionDecisionDto decision,
            HttpServletRequest request
    ) {
        UUID adminId = (UUID) request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        ExtensionRequestResponse response = bookingExtensionService
                .processExtensionRequest(extensionId, adminId, false, decision);
        return ResponseEntity.ok(ApiResponse.ok(response, "Extension request rejected."));
    }
}
