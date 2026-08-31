package com.capstone.campus_facility_management.common.enums;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType.Audience;
import lombok.Getter;

/**
 * Loại thông báo in-app / SSE cho workflow đơn mượn.
 * Giá trị {@link #name()} được lưu vào {@code notifications.type}.
 */
@Getter
public enum InAppNotificationType {

    NEW_BORROW_REQUEST(Audience.ADMIN, "Đơn mượn mới chờ duyệt"),
    BORROW_RETURNING(Audience.ADMIN, "Đơn trả thiết bị chờ xác nhận"),
    STALE_PENDING_REMINDER(Audience.ADMIN, "Nhắc: đơn mượn chưa được duyệt"),
    BORROW_CANCELLED(Audience.ADMIN, "Người mượn đã huỷ đơn"),

    BORROW_APPROVED(Audience.USER, "Đơn mượn đã được duyệt"),
    BORROW_REJECTED(Audience.USER, "Đơn mượn đã bị từ chối"),
    BORROW_HANDOVER(Audience.USER, "Bàn giao thiết bị thành công"),
    BORROW_NOT_COLLECTED(Audience.USER, "Không đến nhận thiết bị"),
    RETURN_CONFIRMED(Audience.USER, "Đã xác nhận trả thiết bị"),
    PICKUP_REMINDER(Audience.USER, "Nhắc lịch nhận thiết bị"),

    BORROW_EXTENSION_APPROVED(Audience.USER, "Yêu cầu gia hạn đã được duyệt"),
    BORROW_EXTENSION_REJECTED(Audience.USER, "Yêu cầu gia hạn đã bị từ chối"),
    EXTENSION_CONFLICT(Audience.ADMIN, "Xung đột gia hạn mượn cần xử lý"),

    RETURN_DEADLINE_REMINDER(Audience.USER, "Nhắc nhở: Sắp đến hạn trả thiết bị"),
    BORROW_OVERDUE(Audience.ADMIN, "Đơn mượn quá hạn trả cần xử lý"),
    HANDOVER_REQUESTED(Audience.USER, "Yêu cầu nhận bàn giao thiết bị"),
    HANDOVER_ACCEPTED(Audience.USER, "Yêu cầu bàn giao đã được chấp nhận"),
    HANDOVER_REJECTED(Audience.USER, "Yêu cầu bàn giao đã bị từ chối"),
    HANDOVER_SHORTAGE(Audience.ADMIN, "Thiếu hàng sau bàn giao A→B"),

    /** Admin — giảng viên vừa đặt sảnh (tự CONFIRMED). */
    NEW_VENUE_BOOKING(Audience.ADMIN, "Có đặt sảnh mới"),
    /** Admin — giảng viên gửi yêu cầu gia hạn sảnh, chờ duyệt. */
    NEW_EXTENSION_REQUEST(Audience.ADMIN, "Yêu cầu gia hạn sảnh mới"),

    /** User — admin duyệt gia hạn đặt sảnh. */
    VENUE_EXTENSION_APPROVED(Audience.USER, "Yêu cầu gia hạn sảnh đã được duyệt"),
    /** User — admin từ chối gia hạn đặt sảnh. */
    VENUE_EXTENSION_REJECTED(Audience.USER, "Yêu cầu gia hạn sảnh đã bị từ chối"),

    /** User — lịch đặt sảnh bị đánh dấu vắng mặt (cron scheduler). */
    VENUE_NO_SHOW(Audience.USER, "Lịch đặt sảnh vắng mặt");

    private final Audience audience;
    private final String defaultTitle;

    InAppNotificationType(Audience audience, String defaultTitle) {
        this.audience = audience;
        this.defaultTitle = defaultTitle;
    }

    public static InAppNotificationType fromBorrowEmail(BorrowEmailType emailType) {
        if (emailType == BorrowEmailType.BLACKLIST_WARNING) {
            // BLACKLIST_WARNING has no in-app counterpart: the user is blacklisted
            // (so they can't even create new bookings via the app) and the warning
            // is delivered via email only. Silently returning null is the documented
            // contract for notification callers that may short-circuit.
            return null;
        }
        return switch (emailType) {
            case ADMIN_NEW_REQUEST -> NEW_BORROW_REQUEST;
            case ADMIN_RETURN_SUBMITTED -> BORROW_RETURNING;
            case ADMIN_STALE_PENDING -> STALE_PENDING_REMINDER;
            case ADMIN_CANCELLED -> BORROW_CANCELLED;
            case USER_APPROVED -> BORROW_APPROVED;
            case USER_REJECTED -> BORROW_REJECTED;
            case USER_HANDOVER_BORROWED -> BORROW_HANDOVER;
            case USER_NOT_COLLECTED, USER_NOT_COLLECTED_AUTO -> BORROW_NOT_COLLECTED;
            case USER_RETURN_CONFIRMED -> RETURN_CONFIRMED;
            case USER_PICKUP_REMINDER -> PICKUP_REMINDER;
            case USER_EXTENSION_APPROVED -> BORROW_EXTENSION_APPROVED;
            case USER_EXTENSION_REJECTED -> BORROW_EXTENSION_REJECTED;
            case USER_RETURN_REMINDER -> RETURN_DEADLINE_REMINDER;
            case ADMIN_BORROW_OVERDUE -> BORROW_OVERDUE;
            case USER_HANDOVER_REQUESTED -> HANDOVER_REQUESTED;
            case USER_HANDOVER_ACCEPTED -> HANDOVER_ACCEPTED;
            case USER_HANDOVER_REJECTED -> HANDOVER_REJECTED;
            case ADMIN_HANDOVER_SHORTAGE -> HANDOVER_SHORTAGE;
            // Email-only types — no in-app counterpart (user is notified via Gmail only)
            case USER_EQUIPMENT_REPLACED, USER_QUANTITY_REDUCED -> null;
            case BLACKLIST_WARNING -> null; // unreachable due to guard above; kept for exhaustiveness
        };
    }
}
