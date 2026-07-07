package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.venueDashboard.VenueDashboardResponse;
import com.capstone.campus_facility_management.service.VenueDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin dashboard endpoints for venue statistics and overview.
 */
@RestController
@RequestMapping("/api/v1/admin/venue-dashboard")
@RequiredArgsConstructor
public class VenueDashboardController {

    private final VenueDashboardService venueDashboardService;

    /**
     * Get venue dashboard statistics.
     * Shows overview of venues, bookings, and utilization metrics.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VenueDashboardResponse>> getDashboard() {
        VenueDashboardResponse stats = venueDashboardService.getDashboardStatistics();
        return ResponseEntity.ok(ApiResponse.ok(stats, "Venue dashboard retrieved successfully."));
    }
}
