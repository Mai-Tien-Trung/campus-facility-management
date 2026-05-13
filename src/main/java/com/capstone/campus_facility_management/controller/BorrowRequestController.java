package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.service.IBorrowRequestService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/borrow-requests")
@RequiredArgsConstructor
public class BorrowRequestController {

    @Autowired
    private IBorrowRequestService borrowRequestService;

    // ── POST /api/v1/borrow-requests ─────────────────────────────────────────

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BorrowResponse>> createBorrowRequest(
            @Valid @RequestBody BorrowCreateRequest request,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        BorrowResponse created = borrowRequestService.createBorrowRequest(request, requesterId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Borrow request submitted successfully."));
    }

    // ── GET /api/v1/borrow-requests/history ──────────────────────────────────
    // NOTE: literal paths (/history, /my) MUST be declared BEFORE /{id}

    /**
     * Lấy lịch sử mượn của user đang đăng nhập.
     * Trả về các đơn ở trạng thái APPROVED, BORROWED, RETURNING, RETURNED, REJECTED.
     *
     * Query params (optional):
     *   - page : int — trang bắt đầu từ 0 (default: 0)
     *   - size : int — số item mỗi trang (default: 10)
     */
    @GetMapping("/history")
    public ResponseEntity<ApiResponse<Page<BorrowResponse>>> getBorrowHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<BorrowResponse> result = borrowRequestService.getBorrowHistory(requesterId, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow history retrieved successfully."));
    }

    // ── GET /api/v1/borrow-requests/my ───────────────────────────────────────

    /**
     * Lấy danh sách đơn mượn của chính user đang đăng nhập.
     *
     * Query params (tất cả optional):
     *   - status : BorrowStatus — lọc theo trạng thái (PENDING, APPROVED, …)
     *   - page   : int          — trang bắt đầu từ 0 (default: 0)
     *   - size   : int          — số item mỗi trang (default: 10)
     */
    @GetMapping("/my")
    public ResponseEntity<ApiResponse<Page<BorrowResponse>>> getMyBorrowRequests(
            @RequestParam(required = false) BorrowStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<BorrowResponse> result = borrowRequestService.getMyBorrowRequests(requesterId, status, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow requests retrieved successfully."));
    }

    // ── GET /api/v1/borrow-requests/{id} ─────────────────────────────────────

    /**
     * Lấy chi tiết một đơn mượn theo ID.
     * Chỉ trả về nếu đơn thuộc về user đang đăng nhập.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BorrowResponse>> getBorrowRequestById(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        BorrowResponse result = borrowRequestService.getBorrowRequestById(id, requesterId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow request retrieved successfully."));
    }

    // ── PUT /api/v1/borrow-requests/{id} ─────────────────────────────────────

    /**
     * Cập nhật đơn mượn — chỉ khi status = PENDING.
     * Thay thế toàn bộ nội dung: purpose, dates, items.
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<BorrowResponse>> updateBorrowRequest(
            @PathVariable UUID id,
            @Valid @RequestBody BorrowUpdateRequest request,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        BorrowResponse result = borrowRequestService.updateBorrowRequest(id, request, requesterId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow request updated successfully."));
    }

    // ── DELETE /api/v1/borrow-requests/{id} ──────────────────────────────────

    /**
     * Huỷ đơn mượn — chỉ khi status = PENDING.
     * Giải phóng inventory và đặt status = CANCELLED.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> cancelBorrowRequest(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        borrowRequestService.cancelBorrowRequest(id, requesterId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Borrow request cancelled successfully."));
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private UUID resolveRequesterId(HttpServletRequest httpRequest) {
        UUID id = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (id == null) {
            throw new BadRequestException("Unable to resolve authenticated user.");
        }
        return id;
    }
}
