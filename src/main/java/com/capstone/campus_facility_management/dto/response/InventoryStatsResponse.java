package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class InventoryStatsResponse {

    /** Số loại thiết bị đang active (không tính đã soft delete) */
    private int totalTypes;

    /**
     * Tổng số lượng vật phẩm trong trường = SUM(total_quantity).
     * Áp dụng cho cả BY_SERIAL và BY_QUANTITY.
     */
    private long totalInStock;

    /**
     * Tổng sẵn sàng cho mượn = SUM(available_quantity).
     * Áp dụng cho cả BY_SERIAL và BY_QUANTITY.
     */
    private long totalAvailable;

    /**
     * Các field sau ĐẾM SỐ SKU theo trạng thái.
     * Chỉ có ý nghĩa với BY_SERIAL.
     * BY_QUANTITY không có SKU → đóng góp 0 vào các field này.
     */
    private long totalReserved;
    private long totalBorrowed;
    private long totalMaintenance;
    private long totalDamaged;
    private long totalLost;
}
