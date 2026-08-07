package com.capstone.campus_facility_management.dto.request.handover;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

/**
 * Request borrower B quyết định chấp nhận / từ chối yêu cầu bàn giao.
 *
 * <p>Khi {@code accepted = true}, B phải khai báo tình trạng thiết bị nhận được:
 * <ul>
 *   <li>BY_SERIAL: {@code skuConditions} — tình trạng từng SKU theo B's inspection</li>
 *   <li>BY_QUANTITY: {@code acceptedGoodQuantity} + {@code acceptedDamagedQuantity} +
 *       {@code acceptedLostQuantity}</li>
 * </ul>
 * B's declared conditions là final authority cho việc cập nhật trạng thái kho.
 */
@Data
public class DecideHandoverRequest {

    /** true = chấp nhận, false = từ chối */
    private boolean accepted;

    /** Lý do từ chối (bắt buộc khi accepted = false) */
    private String rejectReason;

    // ─── B's condition declaration (required when accepted = true) ────────────

    /**
     * BY_SERIAL — tình trạng từng SKU theo kiểm tra của B khi nhận.
     * B là final authority — quyết định thực tế cập nhật inventory.
     */
    private List<SkuConditionRequest> skuConditions;

    /**
     * BY_QUANTITY — số thiết bị tốt B xác nhận nhận được.
     */
    @Min(value = 0, message = "Số lượng tốt phải ≥ 0")
    private Integer acceptedGoodQuantity;

    /**
     * BY_QUANTITY — số thiết bị hỏng B xác nhận nhận được.
     */
    @Min(value = 0, message = "Số lượng hỏng phải ≥ 0")
    private Integer acceptedDamagedQuantity;

    /**
     * BY_QUANTITY — số thiết bị B xác nhận bị mất (không nhận được).
     */
    @Min(value = 0, message = "Số lượng mất phải ≥ 0")
    private Integer acceptedLostQuantity;

    // ─── Inner DTOs ───────────────────────────────────────────────────────────

    @Data
    public static class SkuConditionRequest {
        @NotNull(message = "skuId không được null")
        private UUID skuId;
        @NotNull(message = "condition không được null")
        private ItemCondition condition;
    }
}
