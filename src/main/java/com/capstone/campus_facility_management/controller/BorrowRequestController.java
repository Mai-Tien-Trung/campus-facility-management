package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowExtensionRequestDto;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ReturnEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowExtensionResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse;
import com.capstone.campus_facility_management.service.BorrowExtensionService;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import com.capstone.campus_facility_management.service.BorrowUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/borrow-requests")
@RequiredArgsConstructor
public class BorrowRequestController {

    private final BorrowUserService borrowRequestService;
    private final BorrowExtensionService borrowExtensionService;
    private final BorrowOverdueService borrowOverdueService;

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

    // ── GET /api/v1/borrow-requests/my ───────────────────────────────────────
    // NOTE: literal path /my must be declared BEFORE the path variable /{id}
    // so Spring MVC does not try to bind "my" as a UUID and skip this handler.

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

    // ── GET /api/v1/borrow-requests/history ──────────────────────────────────
    // NOTE: must be declared BEFORE /{id} so Spring MVC does not attempt to
    // bind the literal "history" as a UUID path variable.

    /**
     * Lấy lịch sử mượn của user đang đăng nhập.
     *
     * <p>Trả các đơn ở trạng thái: BORROWED, RETURNING, RETURNED, NOT_COLLECTED,
     * REJECTED, CANCELLED — xem {@code BorrowUserServiceImpl.HISTORY_STATUSES}.
     * Loại bỏ DRAFT, PENDING, APPROVED (chưa kết thúc) và OVERDUE (chưa trả).</p>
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

    /**
     * Borrower A — phân tích đơn OVERDUE: ai cần thiết bị tiếp theo, số lượng cần bàn giao.
     */
    @GetMapping("/{id}/overdue-analysis")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<OverdueBorrowResponse>> getOverdueAnalysis(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        UUID requesterId = resolveRequesterId(httpRequest);
        OverdueBorrowResponse result = borrowOverdueService.getOverdueAnalysisForOwner(id, requesterId);
        return ResponseEntity.ok(ApiResponse.ok(result, "OK"));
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

    // ── POST /api/v1/borrow-requests/{id}/submit ─────────────────────────────

    /**
     * User chủ động gửi đơn DRAFT lên admin ngay lập tức.
     * Chuyển DRAFT → PENDING và thông báo admin mà không cần đợi hết 30 phút.
     */
    @PostMapping("/{id}/submit")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BorrowResponse>> submitDraftRequest(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        BorrowResponse result = borrowRequestService.submitDraftRequest(id, requesterId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow request submitted to admin successfully."));
    }

    // ── POST /api/v1/borrow-requests/{id}/return ─────────────────────────────

    /**
     * User nộp trả thiết bị (hỗ trợ early/partial return) kèm ảnh.
     * Đơn phải đang BORROWED hoặc OVERDUE.
     * Có thể trả subset serial và/hoặc một phần số lượng BY_QUANTITY.
     * Trạng thái → RETURNING; sau admin confirm: còn thiết bị → BORROWED/OVERDUE, hết → RETURNED.
     *
     * Request: multipart/form-data
     *   - Part "request"         : JSON (ReturnEquipmentRequest), Content-Type: application/json
     *   - Part "image_<detailId>": file ảnh tương ứng với từng dòng thiết bị
     */
    @PostMapping(value = "/{id}/return", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BorrowResponse>> returnEquipment(
            @PathVariable UUID id,
            @RequestPart("request") @Valid ReturnEquipmentRequest request,
            MultipartHttpServletRequest multipartRequest) {

        UUID requesterId = resolveRequesterId(multipartRequest);
        BorrowResponse result = borrowRequestService.returnEquipment(
                id, requesterId, request, extractReturnImages(multipartRequest));
        return ResponseEntity.ok(ApiResponse.ok(result, "Return request submitted successfully."));
    }

    /**
     * Collects {@code image_<detailId>} parts from the multipart request.
     * {@code @RequestParam Map<String, MultipartFile>} does not reliably bind
     * dynamically named file parts when mixed with {@code @RequestPart} JSON.
     */
    private static Map<String, MultipartFile> extractReturnImages(MultipartHttpServletRequest request) {
        Map<String, MultipartFile> files = new LinkedHashMap<>();
        request.getFileMap().forEach((name, file) -> {
            if (name != null && name.startsWith("image_") && file != null && !file.isEmpty()) {
                files.put(name, file);
            }
        });
        return files;
    }

    // ── POST /api/v1/borrow-requests/{id}/extension ──────────────────────────

    /**
     * User gửi yêu cầu gia hạn cho đơn mượn đang BORROWED.
     * Kết quả: APPROVED (tự duyệt) / REJECTED (trùng đơn đã duyệt) /
     * IN_CONFLICT (trùng đơn PENDING → admin xử lý) / PENDING (chờ đơn DRAFT).
     */
    @PostMapping("/{id}/extension")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BorrowExtensionResponse>> submitExtension(
            @PathVariable UUID id,
            @Valid @RequestBody BorrowExtensionRequestDto request,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        BorrowExtensionResponse result = borrowExtensionService.submitExtension(id, requesterId, request);
        return ResponseEntity.ok(ApiResponse.ok(result, result.getMessage()));
    }

    // ── POST /api/v1/borrow-requests/{id}/extension/preview ──────────────────

    /**
     * Xem trước kết quả gia hạn mà không lưu — giúp FE hiển thị "có thể gia hạn" trước khi gửi.
     */
    @PostMapping("/{id}/extension/preview")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BorrowExtensionResponse>> previewExtension(
            @PathVariable UUID id,
            @Valid @RequestBody BorrowExtensionRequestDto request,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        BorrowExtensionResponse result = borrowExtensionService.previewExtension(id, requesterId, request);
        return ResponseEntity.ok(ApiResponse.ok(result, "OK"));
    }

    // ── GET /api/v1/borrow-requests/{id}/extensions ──────────────────────────

    /**
     * Lịch sử yêu cầu gia hạn của một đơn mượn (chỉ chủ đơn xem được).
     */
    @GetMapping("/{id}/extensions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<BorrowExtensionResponse>>> getExtensions(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {

        UUID requesterId = resolveRequesterId(httpRequest);
        List<BorrowExtensionResponse> result = borrowExtensionService.getExtensionsForBorrow(id, requesterId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Extension history retrieved."));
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
