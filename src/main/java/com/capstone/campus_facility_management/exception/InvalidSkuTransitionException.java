package com.capstone.campus_facility_management.exception;

/**
 * Ném ra khi Admin cố chuyển trạng thái SKU không hợp lệ theo matrix đã định nghĩa,
 * hoặc khi team Borrow truyền fromStatus sai vào returnEquipmentStock().
 * HTTP Status: 400 Bad Request
 */
public class InvalidSkuTransitionException extends RuntimeException {
    public InvalidSkuTransitionException(String message) {
        super(message);
    }
}
