package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.handover.NextAffectedBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Admin-only endpoints cho trang Overdue UI.
 * Base path: /api/v1/admin/overdue
 */
@RestController
@RequestMapping("/api/v1/admin/overdue")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class BorrowOverdueController {

    private final BorrowOverdueService borrowOverdueService;

    /**
     * Lấy danh sách tất cả đơn đang OVERDUE.
     * Bao gồm: thông tin đơn, borrower, danh sách thiết bị, đơn APPROVED tiếp theo bị ảnh hưởng,
     * khả năng Transfer Asset và yêu cầu bàn giao đang PENDING (nếu có).
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<OverdueBorrowResponse>>> getOverdueBorrows() {
        return ResponseEntity.ok(ApiResponse.ok(borrowOverdueService.getOverdueBorrows(), "OK"));
    }

    /**
     * Lấy chi tiết một đơn OVERDUE (dùng trong sheet admin khi mở đơn cụ thể).
     */
    @GetMapping("/{borrowRequestId}")
    public ResponseEntity<ApiResponse<OverdueBorrowResponse>> getOverdueBorrow(
            @PathVariable UUID borrowRequestId) {
        return ResponseEntity.ok(ApiResponse.ok(
                borrowOverdueService.getOverdueBorrowById(borrowRequestId), "OK"));
    }

    /**
     * Tìm đơn APPROVED tiếp theo bị ảnh hưởng bởi một dòng thiết bị cụ thể trong đơn OVERDUE.
     * Dùng để hiển thị thông tin borrower B trước khi admin/A tạo handover request.
     *
     * @param borrowRequestId UUID đơn OVERDUE
     * @param detailId        UUID dòng thiết bị (BorrowRequestDetail)
     */
    @GetMapping("/{borrowRequestId}/details/{detailId}/next-affected")
    public ResponseEntity<ApiResponse<NextAffectedBorrowResponse>> findNextAffectedBorrow(
            @PathVariable UUID borrowRequestId,
            @PathVariable UUID detailId) {
        return ResponseEntity.ok(ApiResponse.ok(
                borrowOverdueService.findNextAffectedBorrow(borrowRequestId, detailId), "OK"));
    }
}
