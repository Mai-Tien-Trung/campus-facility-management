package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;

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

    /** Sau khi user huỷ đơn DRAFT — không gửi thông báo (admin chưa thấy đơn). */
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
     * @param collected {@code true} → BORROWED (không thông báo); {@code false} → NOT_COLLECTED (in-app only)
     */
    void onHandoverFinalized(BorrowRequest request, boolean collected);

    /** Khi scheduler tự huỷ bàn giao do quá hạn (U5). */
    void onPickupAutoExpired(BorrowRequest request);

    /** Khi admin confirm trả cuối cùng và đơn → RETURNED (U6). */
    void onReturnCompleted(BorrowRequest request);

    /** In-app reminder cho admin về đơn PENDING tồn quá lâu (A3 — không Gmail). */
    void remindAdminStalePending(BorrowRequest request, long staleHours);

    /** Gmail reminder một lần/đơn cho user về lịch nhận thiết bị (U7 — không in-app). */
    void remindUserPickup(BorrowRequest request, java.time.Duration timeUntilDeadline);

    /**
     * Yêu cầu gia hạn được duyệt — gửi in-app + Gmail cho người mượn.
     *
     * @param byAdmin {@code true} nếu admin duyệt qua module xung đột; {@code false} nếu hệ thống tự duyệt
     */
    void onExtensionApproved(BorrowExtensionRequest extension, boolean byAdmin);

    /** Yêu cầu gia hạn bị từ chối — gửi in-app + Gmail cho người mượn. */
    void onExtensionRejected(BorrowExtensionRequest extension, boolean byAdmin);

    /** Yêu cầu gia hạn vào xung đột với đơn PENDING — chỉ in-app cho admin. */
    void onExtensionConflictOpened(BorrowExtensionRequest extension);

    // ─────── Overdue workflow ─────────────────────────────────────────────────

    /** Gmail nhắc borrower trước hạn trả (approaching deadline) — một lần/đơn. */
    void remindUserReturnDeadline(BorrowRequest request, java.time.Duration timeUntilDeadline);

    /** Đơn vừa chuyển sang OVERDUE — notify admin qua email + in-app. */
    void onBorrowOverdue(BorrowRequest request);

    /** Borrower B nhận thông báo A muốn bàn giao tài sản — email + in-app cho B. */
    void onHandoverRequested(AssetHandoverRequest handover);

    /** Borrower A nhận thông báo B đã chấp nhận bàn giao — email + in-app cho A. */
    void onHandoverAccepted(AssetHandoverRequest handover);

    /** Borrower A nhận thông báo B đã từ chối bàn giao — email + in-app cho A. */
    void onHandoverRejected(AssetHandoverRequest handover);

    /** Admin — đơn B thiếu hàng sau bàn giao A→B (kho không đủ thay thế DAMAGED/LOST). */
    void onHandoverShortage(BorrowRequest toBorrow, BorrowRequestDetail toDetail, int unmetQuantity,
                            String equipmentName);

    /**
     * Người mượn — thiết bị bị hư/mất đã được thay thế thành công từ kho
     * (shortage == 0 sau thay thế, không xảy ra cắt giảm).
     *
     * <p>Áp dụng cho cả luồng bàn giao kho thường và A→B.</p>
     *
     * @param request       đơn mượn
     * @param detail        dòng thiết bị được thay thế
     * @param replacedCount số thiết bị được thay thế từ kho
     * @param equipmentName tên thiết bị
     */
    void onEquipmentReplaced(BorrowRequest request, BorrowRequestDetail detail,
                             int replacedCount, String equipmentName);

    /**
     * Người mượn — số lượng bị cắt giảm tự động vì kho không đủ hàng sau khi thay thế hết mức.
     *
     * <p>Áp dụng cho cả luồng bàn giao kho thường và A→B.</p>
     *
     * @param request       đơn mượn
     * @param detail        dòng thiết bị bị cắt giảm
     * @param unmet         số lượng không thể đáp ứng (đã được cắt giảm)
     * @param originalQty   số lượng yêu cầu ban đầu
     * @param reducedTo     số lượng sau khi cắt giảm (finalised)
     * @param equipmentName tên thiết bị
     */
    void onQuantityAutoReduced(BorrowRequest request, BorrowRequestDetail detail,
                               int unmet, int originalQty, int reducedTo, String equipmentName);
}
