package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Admin-facing borrow operations.
 * Used exclusively by {@link com.capstone.campus_facility_management.controller.AdminBorrowRequestController}.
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
     * Admin — xác nhận trả từng dòng thiết bị sau khi kiểm tra tình trạng.
     *
     * <ul>
     *   <li>Đơn phải ở trạng thái RETURNING.</li>
     *   <li>Admin có thể ghi đè tình trạng user báo cáo (finalCondition / skuConditions).</li>
     *   <li>Giải phóng inventory của dòng vừa xác nhận:
     *       BY_SERIAL → SKU chuyển sang AVAILABLE / DAMAGED / LOST tuỳ condition;
     *       BY_QUANTITY → cộng lại available_quantity.</li>
     *   <li>Khi TẤT CẢ các dòng confirmed đều đã returnConfirmedByAdmin → đơn → RETURNED.</li>
     * </ul>
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     * @param request   thông tin xác nhận (optional override condition + note)
     */
    BorrowResponse confirmReturnDetail(UUID requestId, UUID detailId, ConfirmReturnDetailRequest request);
}
