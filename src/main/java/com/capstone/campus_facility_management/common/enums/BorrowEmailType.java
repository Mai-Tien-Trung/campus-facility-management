package com.capstone.campus_facility_management.common.enums;

/**
 * Loại email gửi trong workflow đơn mượn thiết bị.
 *
 * <p>4 loại gửi cho Admin (broadcast all active admins) và 7 loại gửi cho người mượn.
 * Mỗi enum gắn với một template Thymeleaf trong {@code src/main/resources/templates/} và
 * một subject hiển thị trên hộp thư.</p>
 */
public enum BorrowEmailType {

    // ── Admin recipients ────────────────────────────────────────────────────
    /** A1 — User vừa tạo đơn mượn (PENDING) */
    ADMIN_NEW_REQUEST(
            "borrow-admin-new-request",
            "[Campus FM] Đơn mượn mới chờ duyệt",
            Audience.ADMIN),

    /** A2 — User vừa nộp đơn trả (RETURNING) */
    ADMIN_RETURN_SUBMITTED(
            "borrow-admin-return-submitted",
            "[Campus FM] Đơn trả thiết bị chờ xác nhận",
            Audience.ADMIN),

    /** A3 — Reminder: đơn PENDING tồn quá lâu (gửi định kỳ) */
    ADMIN_STALE_PENDING(
            "borrow-admin-stale-pending",
            "[Campus FM] Nhắc nhở: đơn mượn chưa được duyệt",
            Audience.ADMIN),

    /** A4 — User tự huỷ đơn (PENDING → CANCELLED) */
    ADMIN_CANCELLED(
            "borrow-admin-cancelled",
            "[Campus FM] Người mượn đã huỷ đơn",
            Audience.ADMIN),

    // ── Borrower (lecturer) recipients ──────────────────────────────────────
    /** U1 — Đơn được duyệt (PENDING → APPROVED) */
    USER_APPROVED(
            "borrow-user-approved",
            "[Campus FM] Đơn mượn đã được duyệt",
            Audience.USER),

    /** U2 — Đơn bị từ chối toàn bộ (PENDING → REJECTED) */
    USER_REJECTED(
            "borrow-user-rejected",
            "[Campus FM] Đơn mượn đã bị từ chối",
            Audience.USER),

    /** U3 — Admin xác nhận bàn giao (APPROVED → BORROWED) */
    USER_HANDOVER_BORROWED(
            "borrow-user-handover-borrowed",
            "[Campus FM] Bàn giao thiết bị thành công",
            Audience.USER),

    /** U4 — Admin đánh dấu không nhận (APPROVED → NOT_COLLECTED, manual) */
    USER_NOT_COLLECTED(
            "borrow-user-not-collected",
            "[Campus FM] Đơn mượn được ghi nhận không đến nhận",
            Audience.USER),

    /** U5 — Hệ thống tự đánh dấu không nhận sau 24h (auto NOT_COLLECTED) */
    USER_NOT_COLLECTED_AUTO(
            "borrow-user-not-collected-auto",
            "[Campus FM] Đơn mượn đã hết hạn nhận thiết bị",
            Audience.USER),

    /** U6 — Đơn hoàn tất (RETURNING → RETURNED) */
    USER_RETURN_CONFIRMED(
            "borrow-user-return-confirmed",
            "[Campus FM] Đã xác nhận trả thiết bị — đơn hoàn tất",
            Audience.USER),

    /** U7 — Reminder: sắp tới ngày nhận thiết bị (gửi định kỳ) */
    USER_PICKUP_REMINDER(
            "borrow-user-pickup-reminder",
            "[Campus FM] Nhắc lịch nhận thiết bị sắp tới",
            Audience.USER),

    /** U8 — Yêu cầu gia hạn mượn được duyệt (admin hoặc tự động) */
    USER_EXTENSION_APPROVED(
            "borrow-user-extension-approved",
            "[Campus FM] Yêu cầu gia hạn mượn đã được duyệt",
            Audience.USER),

    /** U9 — Yêu cầu gia hạn mượn bị từ chối */
    USER_EXTENSION_REJECTED(
            "borrow-user-extension-rejected",
            "[Campus FM] Yêu cầu gia hạn mượn đã bị từ chối",
            Audience.USER),

    /** U10 — Nhắc user trước hạn trả thiết bị (approaching deadline reminder) */
    USER_RETURN_REMINDER(
            "borrow-user-return-reminder",
            "[Campus FM] Nhắc nhở: Sắp đến hạn trả thiết bị",
            Audience.USER),

    /** A5 — Đơn mượn quá hạn trả — admin cần xử lý */
    ADMIN_BORROW_OVERDUE(
            "borrow-admin-overdue",
            "[Campus FM] Đơn mượn quá hạn trả cần xử lý",
            Audience.ADMIN),

    /** U11 — Người mượn B nhận yêu cầu bàn giao thiết bị từ người mượn A */
    USER_HANDOVER_REQUESTED(
            "borrow-user-handover-requested",
            "[Campus FM] Yêu cầu nhận bàn giao thiết bị",
            Audience.USER),

    /** U12 — Người mượn A nhận thông báo B đã chấp nhận bàn giao */
    USER_HANDOVER_ACCEPTED(
            "borrow-user-handover-accepted",
            "[Campus FM] Yêu cầu bàn giao đã được chấp nhận",
            Audience.USER),

    /** U13 — Người mượn A nhận thông báo B đã từ chối bàn giao */
    USER_HANDOVER_REJECTED(
            "borrow-user-handover-rejected",
            "[Campus FM] Yêu cầu bàn giao đã bị từ chối",
            Audience.USER),

    /** A6 — Đơn B thiếu hàng sau bàn giao A→B, admin cần cắt giảm */
    ADMIN_HANDOVER_SHORTAGE(
            "borrow-admin-handover-shortage",
            "[Campus FM] Thiếu hàng sau bàn giao A→B",
            Audience.ADMIN),

    /**
     * U14 — Kho thiếu hàng nhưng đã tìm thay thế thành công (BY_SERIAL/BY_QUANTITY).
     * Gửi cho người mượn khi một hoặc nhiều thiết bị hư/mất được thay thế từ kho.
     */
    USER_EQUIPMENT_REPLACED(
            "borrow-user-equipment-replaced",
            "[Campus FM] Đã thay thế thiết bị từ kho cho đơn mượn của bạn",
            Audience.USER),

    /**
     * U15 — Số lượng bị cắt giảm tự động vì kho không đủ sau khi đã thay thế hết mức có thể.
     * Gửi cho người mượn khi số lượng được xác nhận thấp hơn số lượng yêu cầu ban đầu.
     */
    USER_QUANTITY_REDUCED(
            "borrow-user-quantity-reduced",
            "[Campus FM] Số lượng mượn đã được điều chỉnh do kho không đủ thiết bị",
            Audience.USER),

    /** W1 — Admin gửi cảnh báo tới user đang bị blacklist (auto do credits < 50) */
    BLACKLIST_WARNING(
            "blacklist-warning",
            "[Campus FM] Cảnh báo tài khoản — điểm uy tín thấp",
            Audience.USER);

    private final String templateName;
    private final String subject;
    private final Audience audience;

    BorrowEmailType(String templateName, String subject, Audience audience) {
        this.templateName = templateName;
        this.subject = subject;
        this.audience = audience;
    }

    public String getTemplateName() {
        return templateName;
    }

    public String getSubject() {
        return subject;
    }

    public Audience getAudience() {
        return audience;
    }

    public boolean isAdminEmail() {
        return audience == Audience.ADMIN;
    }

    public enum Audience {
        ADMIN, USER
    }
}
