package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;
import java.util.UUID;

/**
 * Payload gửi khi admin xác nhận trả từng dòng thiết bị.
 *
 * - {@code finalCondition}  : Ghi đè tình trạng user báo cáo cho thiết bị BY_QUANTITY.
 *                             Bỏ qua nếu thiết bị là BY_SERIAL.
 * - {@code skuConditions}   : Ghi đè tình trạng từng SKU cho thiết bị BY_SERIAL.
 *                             Bỏ qua nếu thiết bị là BY_QUANTITY.
 * - {@code adminNote}       : Ghi chú tùy chọn của admin.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmReturnDetailRequest {

    /**
     * Tình trạng thực tế admin xác nhận khi kiểm tra (BY_QUANTITY).
     * Nếu null, giữ nguyên tình trạng user đã báo cáo.
     */
    private ItemCondition finalCondition;

    /**
     * Ghi đè tình trạng từng SKU (BY_SERIAL).
     * Nếu null hoặc rỗng, giữ nguyên tình trạng user đã báo cáo.
     */
    @Valid
    private List<SkuCondition> skuConditions;

    /** Ghi chú của admin (tuỳ chọn). */
    private String adminNote;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SkuCondition {

        @NotNull(message = "skuId không được để trống.")
        private UUID skuId;

        @NotNull(message = "condition không được để trống.")
        private ItemCondition condition;
    }
}
