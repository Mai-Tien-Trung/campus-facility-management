package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;
import java.util.UUID;

/**
 * Payload gửi kèm khi user nộp đơn trả thiết bị.
 * Gửi dưới dạng multipart/form-data:
 *   - Part "request"  : JSON của DTO này (Content-Type: application/json)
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
         * Tình trạng khi trả — bắt buộc với thiết bị BY_QUANTITY.
         * Với BY_SERIAL: bỏ qua field này, dùng skuConditions.
         */
        private ItemCondition returnCondition;

        /** Ghi chú tùy chọn của user khi trả dòng thiết bị này. */
        private String note;

        /**
         * Tình trạng từng SKU khi trả — chỉ dùng cho thiết bị BY_SERIAL.
         * Bỏ qua nếu thiết bị là BY_QUANTITY.
         */
        @Valid
        private List<ReturnSkuConditionRequest> skuConditions;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReturnSkuConditionRequest {

        @NotNull(message = "skuId không được để trống.")
        private UUID skuId;

        @NotNull(message = "Tình trạng SKU không được để trống.")
        private ItemCondition condition;
    }
}
