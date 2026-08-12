package com.capstone.campus_facility_management.dto.request.returnEquipments;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Payload gửi kèm khi user nộp đơn trả thiết bị.
 * Gửi dưới dạng multipart/form-data:
 *   - Part "request"          : JSON của DTO này (Content-Type: application/json)
 *   - Part "image_<detailId>" : file ảnh tương ứng với từng dòng thiết bị
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReturnEquipmentRequest {

    @NotEmpty(message = "Phải có ít nhất một dòng thiết bị để trả.")
    @Valid
    private List<ReturnItemRequest> items;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReturnItemRequest {

        @NotNull(message = "detailId không được để trống.")
        private UUID detailId;

        /**
         * Phân bổ số lượng theo tình trạng — bắt buộc với thiết bị BY_QUANTITY.
         * Early return: tổng quantity phải trong khoảng [1, outstandingQuantity].
         * Với BY_SERIAL: bỏ qua field này, dùng skuConditions.
         */
        @Valid
        private List<QuantityBreakdownRequest> quantityBreakdown;

        /** Ghi chú tùy chọn của user khi trả dòng thiết bị này. */
        private String note;

        /**
         * Tình trạng từng SKU khi trả — chỉ dùng cho thiết bị BY_SERIAL.
         * Early return: chỉ cần gửi các SKU muốn trả trong batch này (subset).
         */
        @Valid
        private List<SkuConditionRequest> skuConditions;
    }
}
