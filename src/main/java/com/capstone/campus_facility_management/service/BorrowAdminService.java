package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.controller.BorrowAdminRequestController;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ConfirmHandoverRequest;
import com.capstone.campus_facility_management.dto.request.borrow.UrgentBorrowRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Admin-facing borrow operations.
 * Used exclusively by {@link BorrowAdminRequestController}.
 */
public interface BorrowAdminService {

    /**
     * Admin — lấy tất cả đơn mượn của mọi user (phân trang, có filter).
     *
     * @param status   lọc theo trạng thái; null = tất cả
     * @param keyword  tìm theo tên / email requester (optional)
     * @param pageable phân trang
     */
    Page<BorrowResponse> getAllBorrowRequests(BorrowStatus status, String keyword, Pageable pageable);

    /**
     * Admin — lịch sử đơn mượn: NOT_COLLECTED, BORROWED, RETURNED, REJECTED.
     *
     * @param status   lọc một trạng thái trong nhóm trên; null = cả bốn
     * @param keyword  tìm theo tên / email requester (optional)
     * @param pageable phân trang
     */
    Page<BorrowResponse> getBorrowHistory(BorrowStatus status, String keyword, Pageable pageable);

    /**
     * Admin — xác nhận một dòng thiết bị trong đơn mượn.
     * Khi tất cả dòng đều có quyết định và ít nhất 1 confirmed → APPROVED.
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị cần xác nhận
     */
    BorrowResponse confirmBorrowDetail(UUID requestId, UUID detailId);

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
     * Admin — xác nhận trả từng dòng thiết bị sau khi kiểm tra tình trạng.
     *
     * <ul>
     *   <li>Đơn phải ở trạng thái RETURNING.</li>
     *   <li>Admin có thể ghi đè tình trạng user báo cáo (quantityBreakdown / skuConditions).</li>
     *   <li>Giải phóng inventory của dòng vừa xác nhận:
     *       BY_SERIAL → SKU chuyển sang AVAILABLE / DAMAGED / LOST tuỳ condition;
     *       BY_QUANTITY → cộng lại available_quantity chỉ phần GOOD trong breakdown.</li>
     *   <li>Khi TẤT CẢ các dòng confirmed đều đã returnConfirmedByAdmin → đơn → RETURNED.</li>
     * </ul>
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     * @param request   thông tin xác nhận (optional override condition + note)
     */
    BorrowResponse confirmReturnDetail(UUID requestId, UUID detailId, ConfirmReturnDetailRequest request);
}
