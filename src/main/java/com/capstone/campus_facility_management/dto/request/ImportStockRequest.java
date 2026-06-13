package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Future;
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
     */
    @NotNull(message = "Warranty expiry date is required.")
    private OffsetDateTime warrantyExpiresAt;

    private String supplier;

    private String note;
}
