package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.entity.BorrowRequest;

/**
 * Trung tâm gửi email cho workflow đơn mượn — gom mọi hook lại một chỗ.
 * Mọi caller chỉ cần truyền {@link BorrowRequest} và sự kiện vừa xảy ra.
 *
 * <p>Service tự chịu trách nhiệm:
 * <ul>
 *   <li>Xác định người nhận (broadcast admin hoặc requester)</li>
 *   <li>Build template model (mã đơn, link, mốc thời gian…)</li>
 *   <li>Áp dụng idempotency — không gửi trùng một loại email cho cùng đơn</li>
 *   <li>Gọi {@link EmailService#sendBorrowEmail} (đã {@code @Async})</li>
 * </ul>
 */
public interface BorrowNotificationService {

    /** Sau khi user tạo đơn → notify all admins (A1). */
    void onRequestCreated(BorrowRequest request);

    /** Sau khi user huỷ đơn → notify all admins (A4). */
    void onRequestCancelled(BorrowRequest request);

    /** Sau khi user nộp đơn trả → notify all admins (A2). */
    void onReturnSubmitted(BorrowRequest request);

    /**
     * Sau khi admin/inventory resolve trạng thái đơn (APPROVED hoặc REJECTED).
     * Service tự bỏ qua nếu {@code previousStatus} đã trùng status hiện tại.
     */
    void onRequestResolved(BorrowRequest request, BorrowStatus previousStatus);

    /**
     * Sau khi admin xác nhận bàn giao thủ công.
     * @param collected {@code true} → BORROWED (U3); {@code false} → NOT_COLLECTED (U4)
     */
    void onHandoverFinalized(BorrowRequest request, boolean collected);

    /** Khi scheduler tự huỷ bàn giao do quá hạn (U5). */
    void onPickupAutoExpired(BorrowRequest request);

    /** Khi admin confirm trả cuối cùng và đơn → RETURNED (U6). */
    void onReturnCompleted(BorrowRequest request);

    /** Reminder hằng ngày cho admin về một đơn PENDING tồn quá lâu (A3). */
    void remindAdminStalePending(BorrowRequest request, long staleHours);

    /** Reminder cho user về lịch nhận thiết bị sắp tới (U7). */
    void remindUserPickup(BorrowRequest request, java.time.Duration timeUntilDeadline);
}
