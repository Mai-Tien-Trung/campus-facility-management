package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.PublicStatsResponse;
import com.capstone.campus_facility_management.service.PublicStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nhóm endpoint không cần đăng nhập, phục vụ trang landing.
 *
 * Toàn bộ /api/v1/public/** đã được mở permitAll trong SecurityConfig, nên chỉ
 * đặt ở đây những dữ liệu thật sự công khai được — hiện chỉ có số đếm tổng quan.
 */
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicStatsController {

    private final PublicStatsService publicStatsService;

    // ── GET /api/v1/public/stats ──────────────────────────────
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<PublicStatsResponse>> getStats() {
        return ResponseEntity.ok(
                ApiResponse.ok(publicStatsService.getPublicStats(), "Public stats retrieved successfully.")
        );
    }
}
