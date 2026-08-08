package com.capstone.campus_facility_management.common.enums;

/**
 * Hành động / sự kiện vòng đời của một đơn mượn (Borrow Request History).
 * Không bao gồm sự cố người mượn (NOT_COLLECTED/OVERDUE/DAMAGED/LOST incidents).
 */
public enum BorrowRequestHistoryAction {

    /** Tạo đơn DRAFT. */
    CREATED,

    /** User submit / scheduler promote DRAFT → PENDING. */
    SUBMITTED,

    /** Admin duyệt (PENDING → APPROVED). */
    APPROVED,

    /** Admin từ chối toàn bộ (PENDING → REJECTED). */
    REJECTED,

    /** User hủy đơn DRAFT. */
    CANCELLED,

    /** Tạo đơn khẩn cấp (trực tiếp BORROWED). */
    URGENT_CREATED,

    /** Bàn giao kho / A→B — đơn chuyển BORROWED. */
    HANDOVER_COLLECTED,

    /** Đánh dấu không nhận (APPROVED → NOT_COLLECTED) — lifecycle only; incident riêng. */
    MARKED_NOT_COLLECTED,

    /** Scheduler đánh dấu quá hạn (BORROWED → OVERDUE) — lifecycle only; incident riêng. */
    MARKED_OVERDUE,

    /** User nộp trả (→ RETURNING). */
    RETURN_SUBMITTED,

    /** Admin xác nhận trả một phần — vẫn còn outstanding. */
    RETURN_PARTIAL,

    /** Trả đủ — RETURNED. */
    RETURNED,

    /** Gia hạn được duyệt (đổi expectedReturnDate). */
    EXTENSION_APPROVED
}
