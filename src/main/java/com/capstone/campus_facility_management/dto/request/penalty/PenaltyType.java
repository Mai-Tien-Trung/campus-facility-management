package com.capstone.campus_facility_management.dto.request.penalty;

/**
 * Phân loại penalty — chọn bảng lưu trữ + đường đi validation ở tầng service.
 *
 * <ul>
 *   <li>{@link #VENUE}  → venue_booking_penalties (vi phạm liên quan đặt sảnh)</li>
 *   <li>{@link #BORROW} → equipment_borrow_penalties (vi phạm liên quan mượn thiết bị)</li>
 * </ul>
 */
public enum PenaltyType {
    VENUE,
    BORROW
}
