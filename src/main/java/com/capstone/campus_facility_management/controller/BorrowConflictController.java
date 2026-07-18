package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.borrow.ResolveConflictRequest;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictGroupResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictSummaryResponse;
import com.capstone.campus_facility_management.service.BorrowConflictService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/borrow-conflicts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class BorrowConflictController {

    private final BorrowConflictService borrowConflictService;

    /**
     * Lấy tất cả nhóm xung đột đang mở.
     * Mỗi nhóm chứa các dòng PENDING đang tranh nhau cùng thiết bị / khung thời gian.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<ConflictGroupResponse>>> getConflictGroups() {
        List<ConflictGroupResponse> groups = borrowConflictService.getConflictGroups();
        return ResponseEntity.ok(ApiResponse.ok(groups,
                groups.isEmpty()
                        ? "Không có xung đột nào đang mở."
                        : groups.size() + " nhóm xung đột đang mở."));
    }

    /**
     * Thống kê tóm tắt — dùng để hiển thị badge đếm trên tab điều hướng.
     */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<ConflictSummaryResponse>> getSummary() {
        ConflictSummaryResponse summary = borrowConflictService.getSummary();
        return ResponseEntity.ok(ApiResponse.ok(summary, "OK"));
    }

    /**
     * Giải quyết xung đột trong một thao tác:
     * duyệt {@code approveDetailIds} và từ chối {@code disapproveDetailIds} với cùng {@code rejectNote}.
     */
    @PostMapping("/resolve")
    public ResponseEntity<ApiResponse<Void>> resolveConflict(
            @Valid @RequestBody ResolveConflictRequest request,
            HttpServletRequest httpRequest) {
        UUID adminId = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        borrowConflictService.resolveConflict(request, adminId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Xung đột đã được giải quyết."));
    }
}
