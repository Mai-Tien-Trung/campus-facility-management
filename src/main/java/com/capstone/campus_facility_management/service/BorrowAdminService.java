package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.controller.BorrowAdminRequestController;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowConfirmDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ConfirmHandoverRequest;
import com.capstone.campus_facility_management.dto.request.borrow.DeductBorrowDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.UrgentBorrowRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ResolveShortageDetailRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.AdminBorrowDateOption;
import com.capstone.campus_facility_management.dto.response.borrow.AvailableSkuResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ResolveShortageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Admin-facing borrow operations.
 * Used exclusively by {@link BorrowAdminRequestController}.
 */
public interface BorrowAdminService {

    /**
     * Admin — đơn đang xử lý (PENDING, APPROVED, BORROWED, RETURNING).
     *
     * @param status   lọc theo trạng thái; null = cả bốn trạng thái trên
     * @param keyword  tìm theo mã đơn, mục đích, hoặc email người mượn (optional)
     * @param borrowDate lọc theo ngày mượn dự kiến (inclusive, múi giờ VN); null = tất cả ngày
     * @param pageable   phân trang
     */
    Page<BorrowResponse> getAllBorrowRequests(
            BorrowStatus status, String keyword, LocalDate borrowDate, Pageable pageable);

    /**
     * Admin — danh sách ngày mượn dự kiến có trong đơn đang xử lý (facet filter).
     *
     * @param status  cùng phạm vi tab workflow; null = cả bốn trạng thái active
     * @param keyword cùng ô tìm kiếm (optional)
     */
    List<AdminBorrowDateOption> listActiveBorrowDates(BorrowStatus status, String keyword);

    /**
     * Admin — lịch sử đơn mượn: NOT_COLLECTED, RETURNED, REJECTED.
     *
     * @param status   lọc một trạng thái trong nhóm trên; null = cả ba
     * @param keyword  tìm theo mã đơn, mục đích, hoặc email người mượn (optional)
     * @param pageable phân trang
     */
    Page<BorrowResponse> getBorrowHistory(BorrowStatus status, String keyword, Pageable pageable);

    /**
     * Admin — chi tiết một đơn mượn theo ID (mọi trạng thái).
     *
     * @param requestId UUID của đơn mượn
     */
    BorrowResponse getBorrowRequestById(UUID requestId);

    /**
     * Admin — lấy danh sách serial khả dụng trong khung giờ của dòng để chọn khi trừ kho (BY_SERIAL).
     * Trả về empty list nếu thiết bị là BY_QUANTITY hoặc đơn không hợp lệ.
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     */
    List<AvailableSkuResponse> getAvailableSkusForDeduct(UUID requestId, UUID detailId);

    /**
     * Admin — trừ kho thủ công trước khi duyệt (tuỳ chọn, chỉ áp dụng đơn thường PENDING).
     * Đơn khẩn cấp không hỗ trợ thao tác này.
     * Chỉ có thể thực hiện một lần; sau khi trừ, disapprove / NOT_COLLECTED sẽ hoàn lại kho.
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     * @param request   số lượng muốn trừ (null = dùng requestedQuantity)
     */
    BorrowResponse deductBorrowDetail(UUID requestId, UUID detailId, DeductBorrowDetailRequest request);

    /**
     * Admin — xác nhận một dòng thiết bị trong đơn mượn.
     * Khi tất cả dòng đều có quyết định và ít nhất 1 confirmed → APPROVED.
     * Bắt buộc gắn {@code pickupLocation} (nơi lấy) — chỉ text hiển thị, không đụng inventory.
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị cần xác nhận
     * @param request   nơi lấy thiết bị
     */
    BorrowResponse confirmBorrowDetail(UUID requestId, UUID detailId, BorrowConfirmDetailRequest request);

    /**
     * Admin — danh sách nơi lấy đã từng dùng (DISTINCT) để gợi ý khi duyệt.
     */
    List<String> listPickupLocations();

    /**
     * Admin — từ chối một dòng thiết bị trong đơn mượn.
     * Logic cuối sau khi tất cả dòng có quyết định:
     *   - Ít nhất 1 confirmed  → APPROVED + giải phóng inventory các dòng disapproved
     *   - Tất cả disapproved   → REJECTED + giải phóng toàn bộ inventory
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị cần từ chối
     * @param request   ghi chú lý do từ chối
     */
    BorrowResponse disapproveBorrowDetail(UUID requestId, UUID detailId, BorrowDisapproveDetailRequest request);

    /**
     * Admin — xác nhận bàn giao (APPROVED → BORROWED hoặc NOT_COLLECTED).
     *
     * <ul>
     *   <li>{@code collected = true} → đánh dấu các dòng chưa bàn giao; BY_SERIAL: RESERVED → BORROWED.
     *       Đơn chỉ chuyển BORROWED khi <b>tất cả</b> dòng confirmed đã bàn giao
     *       (kể cả dòng đã nhận qua A→B). Nếu còn dòng chờ → giữ APPROVED.</li>
     *   <li>{@code collected = false} → NOT_COLLECTED; giải phóng inventory các dòng đã duyệt.
     *       Không cho phép nếu đã có dòng bàn giao trước đó.</li>
     * </ul>
     *
     * @param requestId UUID của đơn mượn
     * @param request   collected + optional adminNote
     */
    BorrowResponse confirmHandover(UUID requestId, ConfirmHandoverRequest request);



    /**
     * Admin — tạo đơn mượn khẩn cấp, bỏ qua toàn bộ quy trình DRAFT/PENDING/APPROVED.
     * Đơn được tạo trực tiếp ở trạng thái BORROWED với tất cả dòng đã xác nhận.
     * Người mượn được chọn qua {@code request.requesterId}; inventory được trừ ngay lập tức.
     *
     * @param request  thông tin đơn mượn khẩn cấp (gồm requesterId)
     * @param adminId  UUID của admin đang thực hiện thao tác (audit log)
     */
    BorrowResponse createUrgentBorrowRequest(UrgentBorrowRequest request, UUID adminId);

    /**
     * Tự động đánh dấu NOT_COLLECTED cho đơn APPROVED quá hạn nhận (expectedBorrowDate + 24h).
     *
     * @return số đơn đã cập nhật
     */
    int expireApprovedNotCollected();

    /**
     * Admin — xác nhận trả (hỗ trợ early/partial) từng dòng thiết bị sau khi kiểm tra tình trạng.
     *
     * <ul>
     *   <li>Đơn phải ở trạng thái RETURNING.</li>
     *   <li>Chỉ xác nhận batch đang pending (user đã nộp trả một phần hoặc toàn bộ).</li>
     *   <li>Admin có thể ghi đè tình trạng user báo cáo (quantityBreakdown / skuConditions).</li>
     *   <li>Giải phóng inventory của batch vừa xác nhận; giảm outstandingQuantity.</li>
     *   <li>Nếu còn thiết bị outstanding → BORROWED/OVERDUE; hết → RETURNED.</li>
     * </ul>
     */
    BorrowResponse confirmReturnDetail(UUID requestId, UUID detailId,
                                       ConfirmReturnDetailRequest request, UUID adminId);

    /**
     * Admin — cắt giảm dòng thiết bị về số lượng tối thiểu B đang giữ sau bàn giao A→B
     * (khi kho không đủ thay thế DAMAGED/LOST).
     */
    ResolveShortageResponse resolveShortage(UUID requestId, UUID detailId, ResolveShortageDetailRequest request);
}
