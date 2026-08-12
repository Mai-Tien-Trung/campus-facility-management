package com.capstone.campus_facility_management.common.enums;

/**
 * Loại sự cố liên quan đến người mượn thiết bị.
 * Dùng để ghi nhận lịch sử vi phạm / sự cố trong toàn bộ luồng mượn.
 */
public enum BorrowerIncidentType {

    /** Người mượn được duyệt nhưng không đến nhận thiết bị trong khung giờ cho phép. */
    NOT_COLLECTED,

    /** Người mượn chưa trả thiết bị sau ngày hẹn trả (expectedReturnDate). */
    OVERDUE,

    /** Thiết bị bị báo hỏng — xác nhận khi trả hoặc qua bàn giao A→B. */
    DAMAGED,

    /** Thiết bị bị báo mất — xác nhận khi trả hoặc qua bàn giao A→B. */
    LOST
}
