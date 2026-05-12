package com.capstone.campus_facility_management.repository.projection;

/**
 * Projection thống kê items của 1 phiếu kiểm kê — trả về từ 1 query duy nhất.
 * Thay cho 4 câu COUNT riêng lẻ trong toSessionResponse().
 */
public interface SessionStatsProjection {

    /** Tổng số items trong phiếu */
    long getTotalItems();

    /** Số items is_found = true (bao gồm cả autoConfirmed) */
    long getFoundItems();

    /**
     * Số items thực sự chưa xử lý:
     * (is_found IS NULL OR is_found = false) AND is_auto_confirmed = false
     */
    long getPendingItems();

    /** Số items hệ thống tự xác nhận (BORROWED/RESERVED) */
    long getAutoConfirmedItems();
}
