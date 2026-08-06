package com.capstone.campus_facility_management.common.enums;

public enum BorrowStatus {

    /** Vừa tạo, đang trong cửa sổ 30 phút — user có thể sửa/hủy, ẩn với admin. */
    DRAFT,

    PENDING,
    APPROVED,
    REJECTED,
    BORROWED,
    NOT_COLLECTED,

    /**
     * Đơn BORROWED đã quá hạn trả (expectedReturnDate đã qua) nhưng chưa được giải quyết.
     * Scheduler tự động chuyển BORROWED → OVERDUE khi quá hạn.
     * Admin xử lý thông qua trang Overdue UI.
     */
    OVERDUE,

    RETURNING,
    RETURNED,
    CANCELLED
}
