package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.handover.CreateHandoverRequest;
import com.capstone.campus_facility_management.dto.request.handover.DecideHandoverRequest;
import com.capstone.campus_facility_management.dto.response.handover.AssetHandoverResponse;
import com.capstone.campus_facility_management.service.AssetHandoverService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Endpoints cho workflow bàn giao tài sản (Asset Handover).
 *
 * <p>Borrower A (đơn OVERDUE) khởi tạo yêu cầu; borrower B chấp nhận/từ chối.</p>
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AssetHandoverController {

    private final AssetHandoverService assetHandoverService;

    // ─────────────────────────────────────────────────────────────────────────
    // Borrower A: create handover
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Borrower A tạo yêu cầu bàn giao tài sản.
     * Chỉ người mượn của đơn OVERDUE được tạo; admin chỉ xem, không xử lý thay.
     *
     * @param borrowRequestId UUID đơn mượn OVERDUE của A
     */
    @PostMapping("/borrow-requests/{borrowRequestId}/handovers")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<ApiResponse<AssetHandoverResponse>> createHandover(
            @PathVariable UUID borrowRequestId,
            @Valid @RequestBody CreateHandoverRequest request,
            HttpServletRequest httpRequest) {
        UUID requesterId = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        AssetHandoverResponse response = assetHandoverService.createHandover(
                borrowRequestId, requesterId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Yêu cầu bàn giao đã được tạo."));
    }

    /**
     * Lấy tất cả yêu cầu bàn giao của một đơn OVERDUE (borrower A hoặc admin xem lại).
     */
    @GetMapping("/borrow-requests/{borrowRequestId}/handovers")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<AssetHandoverResponse>>> getHandoversForBorrow(
            @PathVariable UUID borrowRequestId) {
        return ResponseEntity.ok(ApiResponse.ok(
                assetHandoverService.getHandoversForBorrow(borrowRequestId), "OK"));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Borrower B: decide handover
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Borrower B chấp nhận hoặc từ chối yêu cầu bàn giao. Admin không quyết định thay.
     *
     * @param handoverId UUID của AssetHandoverRequest
     */
    @PatchMapping("/handovers/{handoverId}/decide")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<ApiResponse<AssetHandoverResponse>> decideHandover(
            @PathVariable UUID handoverId,
            @Valid @RequestBody DecideHandoverRequest request,
            HttpServletRequest httpRequest) {
        UUID requesterId = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        return ResponseEntity.ok(ApiResponse.ok(
                assetHandoverService.decideHandover(handoverId, requesterId, request), "OK"));
    }

    /**
     * Borrower B — lấy tất cả yêu cầu bàn giao đang PENDING gửi đến mình.
     * Dùng cho trang Notifications hoặc Dashboard của B.
     */
    @GetMapping("/handovers/pending-for-me")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<AssetHandoverResponse>>> getPendingHandoversForMe(
            HttpServletRequest httpRequest) {
        UUID userId = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        return ResponseEntity.ok(ApiResponse.ok(
                assetHandoverService.getPendingHandoversForBorrowerB(userId), "OK"));
    }
}
