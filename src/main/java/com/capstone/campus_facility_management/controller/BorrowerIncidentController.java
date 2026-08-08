package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.BorrowerIncidentType;
import com.capstone.campus_facility_management.dto.response.incident.BorrowerIncidentResponse;
import com.capstone.campus_facility_management.dto.response.incident.BorrowerIncidentSummaryResponse;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Admin-only: lịch sử sự cố của người mượn thiết bị.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class BorrowerIncidentController {

    private final BorrowerIncidentService borrowerIncidentService;

    /**
     * GET /api/v1/admin/borrower-incidents/summary
     *
     * <p>Danh sách người mượn kèm số sự cố (email + count). Click vào từng dòng để xem chi tiết.
     *
     * <p>Query params:
     * <ul>
     *   <li>{@code keyword} — tìm theo email người mượn (optional)</li>
     *   <li>{@code page} — trang (bắt đầu từ 0, mặc định: 0)</li>
     *   <li>{@code size} — số bản ghi mỗi trang (mặc định: 20)</li>
     * </ul>
     */
    @GetMapping("/borrower-incidents/summary")
    public ResponseEntity<ApiResponse<Page<BorrowerIncidentSummaryResponse>>> getBorrowerSummaries(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        // Unsorted Pageable — ORDER BY nằm trong query (GROUP BY).
        Pageable pageable = PageRequest.of(page, size);

        Page<BorrowerIncidentSummaryResponse> result =
                borrowerIncidentService.getBorrowerSummaries(keyword, pageable);

        return ResponseEntity.ok(ApiResponse.ok(result,
                "Danh sách người mượn có sự cố được lấy thành công."));
    }

    /**
     * GET /api/v1/admin/borrower-incidents
     *
     * <p>Lấy toàn bộ lịch sử sự cố của mọi người mượn, mới nhất trước.
     *
     * <p>Query params:
     * <ul>
     *   <li>{@code type} — lọc theo loại sự cố: NOT_COLLECTED | OVERDUE | DAMAGED | LOST (optional)</li>
     *   <li>{@code keyword} — tìm theo email người mượn (optional)</li>
     *   <li>{@code page} — trang (bắt đầu từ 0, mặc định: 0)</li>
     *   <li>{@code size} — số bản ghi mỗi trang (mặc định: 20)</li>
     * </ul>
     */
    @GetMapping("/borrower-incidents")
    public ResponseEntity<ApiResponse<Page<BorrowerIncidentResponse>>> getAllIncidents(
            @RequestParam(required = false) BorrowerIncidentType type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("occurredAt").descending()
                .and(Sort.by("createdAt").descending()));

        Page<BorrowerIncidentResponse> result =
                borrowerIncidentService.getAllIncidents(type, keyword, pageable);

        return ResponseEntity.ok(ApiResponse.ok(result,
                "Lịch sử sự cố được lấy thành công."));
    }

    /**
     * GET /api/v1/admin/borrowers/{userId}/incidents
     *
     * <p>Lấy lịch sử sự cố của một người mượn, mới nhất trước.
     *
     * <p>Query params:
     * <ul>
     *   <li>{@code type} — lọc theo loại sự cố: NOT_COLLECTED | OVERDUE | DAMAGED | LOST (optional)</li>
     *   <li>{@code page} — trang (bắt đầu từ 0, mặc định: 0)</li>
     *   <li>{@code size} — số bản ghi mỗi trang (mặc định: 20)</li>
     * </ul>
     */
    @GetMapping("/borrowers/{userId}/incidents")
    public ResponseEntity<ApiResponse<Page<BorrowerIncidentResponse>>> getIncidentsByUser(
            @PathVariable UUID userId,
            @RequestParam(required = false) BorrowerIncidentType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("occurredAt").descending()
                .and(Sort.by("createdAt").descending()));

        Page<BorrowerIncidentResponse> result =
                borrowerIncidentService.getIncidentsByUser(userId, type, pageable);

        return ResponseEntity.ok(ApiResponse.ok(result,
                "Lịch sử sự cố của người mượn được lấy thành công."));
    }
}
