package com.capstone.campus_facility_management.exception;

/**
 * Ném ra khi kho không còn đủ số lượng để thực hiện thao tác lock-in.
 * HTTP Status: 409 Conflict
 */
public class InsufficientStockException extends RuntimeException {
    public InsufficientStockException(String message) {
        super(message);
    }
}
