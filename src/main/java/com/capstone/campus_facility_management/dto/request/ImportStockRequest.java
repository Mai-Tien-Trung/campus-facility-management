package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class ImportStockRequest {

    @NotNull(message = "Quantity is required.")
    @Min(value = 1, message = "Quantity must be at least 1.")
    private Integer quantity;

    /**
     * Ngày hết hạn bảo hành cho toàn bộ lô nhập này.
     * Tất cả SKU được sinh ra trong lô sẽ có cùng warrantyExpiresAt.
     * Nếu mua nhiều đợt khác ngày bảo hành → gọi import nhiều lần.
     * Optional — BY_QUANTITY equipment có thể không cần bảo hành.
     */
    private OffsetDateTime warrantyExpiresAt;

    /**
     * Ngày bắt đầu bảo hành (ngày mua hàng).
     * Optional — không gửi = mặc định ngày hiện tại (BE tự set).
     */
    private OffsetDateTime warrantyStartedAt;

    /**
     * Số hợp đồng mua bán của lô hàng.
     * Optional — thay thế PDF bảo hành.
     */
    private String contractNumber;

    private String supplier;

    private String note;
}
