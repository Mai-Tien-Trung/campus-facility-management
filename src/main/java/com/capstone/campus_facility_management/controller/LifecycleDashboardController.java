package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.DashboardGranularity;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.LifecycleDashboardResponse;
import com.capstone.campus_facility_management.service.LifecycleDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

/**
 * Admin dashboard for borrow, repair, and sale/liquidation analytics.
 */
@RestController
@RequestMapping("/api/v1/admin/lifecycle-dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class LifecycleDashboardController {

    private final LifecycleDashboardService lifecycleDashboardService;

    /**
     * One payload for the asset lifecycle page: fulfilled borrows, repair tickets, and sales.
     * {@code from} inclusive, {@code to} exclusive. Defaults to the last 90 days (Asia/Ho_Chi_Minh).
     */
    @GetMapping
    public ResponseEntity<ApiResponse<LifecycleDashboardResponse>> getDashboard(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "WEEK") DashboardGranularity granularity,
            @RequestParam(defaultValue = "8") int limit) {

        LifecycleDashboardResponse stats =
                lifecycleDashboardService.getDashboard(from, to, granularity, limit);
        return ResponseEntity.ok(ApiResponse.ok(stats, "Tổng quan vòng đời thiết bị."));
    }
}
