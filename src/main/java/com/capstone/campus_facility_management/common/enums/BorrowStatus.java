package com.capstone.campus_facility_management.common.enums;

public enum BorrowStatus {

    /** Vừa tạo, đang trong cửa sổ 30 phút — user có thể sửa/hủy, ẩn với admin. */
    DRAFT,

    PENDING,
    APPROVED,
    REJECTED,
    BORROWED,
    NOT_COLLECTED,
    RETURNING,
    RETURNED,
    CANCELLED
}
