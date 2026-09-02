package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowConfirmDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ResolveShortageDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.DueSoonBorrowResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ResolveShortageResponse;
import com.capstone.campus_facility_management.dto.request.borrow.ConfirmHandoverRequest;
import com.capstone.campus_facility_management.dto.request.borrow.DeductBorrowDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.UrgentBorrowRequest;
import com.capstone.campus_facility_management.dto.response.borrow.AdminBorrowDateOption;
import com.capstone.campus_facility_management.dto.response.borrow.AvailableSkuResponse;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowRequestHistoryResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.dto.response.handover.WarehouseHandoverEligibilityResponse;
import com.capstone.campus_facility_management.service.BorrowAdminService;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/borrow-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class BorrowAdminRequestController {

    private final BorrowAdminService borrowRequestService;
    private final BorrowOverdueService borrowOverdueService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;

    /**
     * Tạo đơn mượn khẩn cấp (admin only).
     * Bỏ qua toàn bộ quy trình DRAFT/PENDING/APPROVED — đơn được tạo trực tiếp ở trạng thái BORROWED.
     * Tất cả dòng thiết bị được xác nhận và inventory được trừ ngay lập tức.
     */
    @PostMapping("/urgent")
    public ResponseEntity<ApiResponse<BorrowResponse>> createUrgentBorrowRequest(
            @Valid @RequestBody UrgentBorrowRequest request,
            HttpServletRequest httpRequest) {

        UUID adminId = resolveAdminId(httpRequest);
        BorrowResponse result = borrowRequestService.createUrgentBorrowRequest(request, adminId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(result, "Urgent borrow request created successfully."));
    }

    /**
     * Lấy đơn đang xử lý trong hệ thống (admin only).
     *
     * <p>Mặc định (không truyền {@code status}) chỉ trả PENDING, APPROVED, BORROWED, RETURNING.
     * Đơn OVERDUE xem tab Quá hạn; NOT_COLLECTED / RETURNED / REJECTED xem Lịch sử mượn.</p>
     *
     * Query params (tất cả optional):
     *   - status  : BorrowStatus — lọc một trong PENDING | APPROVED | BORROWED | RETURNING
     *   - keyword    : String       — tìm theo mã đơn, mục đích, hoặc email người mượn
     *   - borrowDate : LocalDate    — lọc theo ngày mượn dự kiến (inclusive, VN)
     *   - page       : int          — trang bắt đầu từ 0 (default: 0)
     *   - size       : int          — số item mỗi trang (default: 20)
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Page<BorrowResponse>>> getAllBorrowRequests(
            @RequestParam(required = false) BorrowStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate borrowDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<BorrowResponse> result = borrowRequestService.getAllBorrowRequests(
                status, keyword, borrowDate, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow requests retrieved successfully."));
    }

    /**
     * Các ngày mượn dự kiến có trong đơn đang xử lý — dùng cho dropdown lọc nhanh.
     *
     * <p>Cùng phạm vi {@code status} và {@code keyword} với danh sách chính, nhưng
     * không áp dụng lọc {@code borrowDate}.</p>
     */
    @GetMapping("/borrow-dates")
    public ResponseEntity<ApiResponse<List<AdminBorrowDateOption>>> listActiveBorrowDates(
            @RequestParam(required = false) BorrowStatus status,
            @RequestParam(required = false) String keyword) {

        List<AdminBorrowDateOption> dates = borrowRequestService.listActiveBorrowDates(status, keyword);
        return ResponseEntity.ok(ApiResponse.ok(dates, "Borrow dates retrieved successfully."));
    }

    /**
     * Đơn BORROWED sắp đến hạn trả (chưa quá hạn).
     *
     * @param withinHours cửa sổ nhìn trước: 24, 48 hoặc 168 (7 ngày); mặc định 24
     */
    @GetMapping("/due-soon")
    public ResponseEntity<ApiResponse<List<DueSoonBorrowResponse>>> getDueSoonBorrows(
            @RequestParam(defaultValue = "24") int withinHours) {
        List<DueSoonBorrowResponse> result = borrowOverdueService.getDueSoonBorrows(
                Duration.ofHours(withinHours));
        return ResponseEntity.ok(ApiResponse.ok(result, "Due-soon borrow requests retrieved successfully."));
    }

    /**
     * Số đơn BORROWED sắp đến hạn trả trong cửa sổ (badge sub-nav).
     */
    @GetMapping("/due-soon/count")
    public ResponseEntity<ApiResponse<Long>> countDueSoonBorrows(
            @RequestParam(defaultValue = "24") int withinHours) {
        long count = borrowOverdueService.countDueSoonBorrows(Duration.ofHours(withinHours));
        return ResponseEntity.ok(ApiResponse.ok(count, "Due-soon count retrieved successfully."));
    }

    /**
     * Lịch sử đơn mượn (admin only): NOT_COLLECTED, RETURNED, REJECTED.
     *
     * Query params (optional):
     *   - status  : BorrowStatus — lọc một trong NOT_COLLECTED | RETURNED | REJECTED; bỏ trống = cả ba
     *   - keyword : String       — tìm theo mã đơn, mục đích, hoặc email người mượn
     *   - page    : int          — default 0
     *   - size    : int          — default 20
     */
    @GetMapping("/history")
    public ResponseEntity<ApiResponse<Page<BorrowResponse>>> getBorrowHistory(
            @RequestParam(required = false) BorrowStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<BorrowResponse> result = borrowRequestService.getBorrowHistory(status, keyword, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow history retrieved successfully."));
    }

    /**
     * Danh sách nơi lấy đã từng dùng (DISTINCT) — gợi ý khi admin duyệt dòng.
     * Không liên quan inventory. Đặt trước /{requestId} để tránh bị bắt làm UUID.
     */
    @GetMapping("/pickup-locations")
    public ResponseEntity<ApiResponse<List<String>>> listPickupLocations() {
        return ResponseEntity.ok(ApiResponse.ok(
                borrowRequestService.listPickupLocations(),
                "Pickup locations retrieved successfully."));
    }

    /**
     * Chi tiết một đơn mượn theo ID (admin only).
     */
    @GetMapping("/{requestId}")
    public ResponseEntity<ApiResponse<BorrowResponse>> getBorrowRequestById(
            @PathVariable UUID requestId) {

        BorrowResponse result = borrowRequestService.getBorrowRequestById(requestId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Borrow request retrieved successfully."));
    }

    /**
     * Timeline vòng đời của một đơn mượn (admin only) — mới nhất trước.
     * Tách biệt với Borrower Incident History và với danh sách /history (list đơn).
     *
     * Query params:
     *   - page : int — default 0
     *   - size : int — default 50
     */
    @GetMapping("/{requestId}/history")
    public ResponseEntity<ApiResponse<Page<BorrowRequestHistoryResponse>>> getRequestLifecycleHistory(
            @PathVariable UUID requestId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        Pageable pageable = PageRequest.of(page, size);
        Page<BorrowRequestHistoryResponse> result =
                borrowRequestHistoryService.getHistory(requestId, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result,
                "Borrow request lifecycle history retrieved successfully."));
    }

    /**
     * Xác nhận bàn giao (admin only). Đơn phải ở trạng thái APPROVED.
     *
     * <ul>
     *   <li>{@code collected: true} → BORROWED (BY_SERIAL: RESERVED → BORROWED).</li>
     *   <li>{@code collected: false} → NOT_COLLECTED + giải phóng inventory các dòng đã duyệt.</li>
     * </ul>
     *
     * @param requestId UUID của đơn mượn
     */
    @PatchMapping("/{requestId}/handover")
    public ResponseEntity<ApiResponse<BorrowResponse>> confirmHandover(
            @PathVariable UUID requestId,
            @Valid @RequestBody ConfirmHandoverRequest request) {

        BorrowResponse result = borrowRequestService.confirmHandover(requestId, request);
        String message = Boolean.TRUE.equals(request.getCollected())
                ? "Đã bàn giao thiết bị. Đơn chuyển sang Đang mượn."
                : "Đã ghi nhận người mượn không đến nhận. Thiết bị đã được trả về kho.";
        return ResponseEntity.ok(ApiResponse.ok(result, message));
    }

    /**
     * Kiểm tra admin có thể bấm "Đã bàn giao" (từ kho) cho đơn APPROVED
     * khi có đơn OVERDUE ảnh hưởng.
     */
    @GetMapping("/{requestId}/warehouse-handover-eligibility")
    public ResponseEntity<ApiResponse<WarehouseHandoverEligibilityResponse>> getWarehouseHandoverEligibility(
            @PathVariable UUID requestId) {
        return ResponseEntity.ok(ApiResponse.ok(
                borrowOverdueService.getWarehouseHandoverEligibility(requestId), "OK"));
    }

    /**
     * Lấy danh sách serial khả dụng trong khung giờ của dòng thiết bị để admin chọn trừ kho.
     * Chỉ áp dụng cho thiết bị BY_SERIAL; trả về empty list cho BY_QUANTITY.
     *
     * @param requestId UUID của đơn mượn (phải ở trạng thái PENDING)
     * @param detailId  UUID của dòng thiết bị
     */
    @GetMapping("/{requestId}/items/{detailId}/available-skus")
    public ResponseEntity<ApiResponse<List<AvailableSkuResponse>>> getAvailableSkusForDeduct(
            @PathVariable UUID requestId,
            @PathVariable UUID detailId) {

        List<AvailableSkuResponse> result =
                borrowRequestService.getAvailableSkusForDeduct(requestId, detailId);
        return ResponseEntity.ok(ApiResponse.ok(result, "Available SKUs retrieved."));
    }

    /**
     * Giảm số lượng trên dòng trước khi duyệt (tuỳ chọn, chỉ đơn thường PENDING).
     * <p>Không trừ tồn kho, không gán serial. Serial vẫn auto-pick lúc duyệt.
     * Ghi chú hiển thị cho user và admin.</p>
     */
    @PatchMapping("/{requestId}/items/{detailId}/deduct")
    public ResponseEntity<ApiResponse<BorrowResponse>> deductBorrowDetail(
            @PathVariable UUID requestId,
            @PathVariable UUID detailId,
            @Valid @RequestBody DeductBorrowDetailRequest request) {

        BorrowResponse result = borrowRequestService.deductBorrowDetail(requestId, detailId, request);
        return ResponseEntity.ok(ApiResponse.ok(result, "Đã trừ số lượng trên đơn thành công."));
    }

    /**
     * Xác nhận một dòng thiết bị cụ thể trong đơn mượn (admin only).
     * Khi tất cả dòng đều có quyết định và ít nhất 1 confirmed → APPROVED.
     * Body bắt buộc {@code pickupLocation} (nơi giáo viên đến lấy).
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     */
    @PatchMapping("/{requestId}/items/{detailId}/confirm")
    public ResponseEntity<ApiResponse<BorrowResponse>> confirmBorrowDetail(
            @PathVariable UUID requestId,
            @PathVariable UUID detailId,
            @Valid @RequestBody BorrowConfirmDetailRequest request) {

        BorrowResponse result = borrowRequestService.confirmBorrowDetail(requestId, detailId, request);
        return ResponseEntity.ok(ApiResponse.ok(result, "Equipment line confirmed successfully."));
    }

    /**
     * Xác nhận trả từng dòng thiết bị sau khi admin kiểm tra tình trạng (admin only).
     *
     * <ul>
     *   <li>Đơn phải ở trạng thái RETURNING.</li>
     *   <li>Admin có thể ghi đè phân bổ số lượng qua {@code quantityBreakdown} (BY_QUANTITY)
     *       hoặc {@code skuConditions} (BY_SERIAL).</li>
     *   <li>Inventory được giải phóng ngay sau khi admin xác nhận.</li>
     *   <li>Khi tất cả dòng confirmed đã được return-confirm → đơn chuyển sang RETURNED.</li>
     * </ul>
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     */
    @PatchMapping("/{requestId}/items/{detailId}/confirm-return")
    public ResponseEntity<ApiResponse<BorrowResponse>> confirmReturnDetail(
            @PathVariable UUID requestId,
            @PathVariable UUID detailId,
            @Valid @RequestBody(required = false) ConfirmReturnDetailRequest request,
            HttpServletRequest httpRequest) {

        ConfirmReturnDetailRequest payload = request != null ? request : new ConfirmReturnDetailRequest();
        BorrowResponse result = borrowRequestService.confirmReturnDetail(
                requestId, detailId, payload, resolveAdminId(httpRequest));
        return ResponseEntity.ok(ApiResponse.ok(result, "Equipment return confirmed successfully."));
    }

    /**
     * Từ chối một dòng thiết bị cụ thể trong đơn mượn (admin only).
     * Khi tất cả dòng đều có quyết định:
     *   - Tất cả disapproved → REJECTED + giải phóng inventory.
     *   - Có ít nhất 1 confirmed → APPROVED + giải phóng inventory các dòng disapproved.
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     */
    @PatchMapping("/{requestId}/items/{detailId}/disapprove")
    public ResponseEntity<ApiResponse<BorrowResponse>> disapproveBorrowDetail(
            @PathVariable UUID requestId,
            @PathVariable UUID detailId,
            @Valid @RequestBody BorrowDisapproveDetailRequest request) {

        BorrowResponse result = borrowRequestService.disapproveBorrowDetail(requestId, detailId, request);
        return ResponseEntity.ok(ApiResponse.ok(result, "Equipment line disapproved successfully."));
    }

    /**
     * Cắt giảm thiếu hàng trên dòng thiết bị (admin only) — tự động về số lượng B đang giữ
     * sau bàn giao A→B khi kho không đủ thay thế DAMAGED/LOST.
     */
    @PatchMapping("/{requestId}/items/{detailId}/resolve-shortage")
    public ResponseEntity<ApiResponse<BorrowResponse>> resolveShortage(
            @PathVariable UUID requestId,
            @PathVariable UUID detailId,
            @Valid @RequestBody ResolveShortageDetailRequest request) {

        ResolveShortageResponse result = borrowRequestService.resolveShortage(requestId, detailId, request);
        String message = String.format(
                "Đã giảm %d thiết bị — còn %d. %s",
                result.getReducedBy(),
                result.getHeld(),
                request.getAdminNote().trim());
        return ResponseEntity.ok(ApiResponse.ok(result.getBorrow(), message));
    }

    private UUID resolveAdminId(HttpServletRequest httpRequest) {
        UUID id = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (id == null) {
            throw new BadRequestException("Unable to resolve authenticated admin.");
        }
        return id;
    }
}
