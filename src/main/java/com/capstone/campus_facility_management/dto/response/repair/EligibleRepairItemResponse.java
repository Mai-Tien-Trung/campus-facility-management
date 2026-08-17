package com.capstone.campus_facility_management.dto.response.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

/**
 * Mục đủ điều kiện thêm vào phiếu sửa chữa.
 * BY_SERIAL: có skuId/skuCode/status=DAMAGED.
 * BY_QUANTITY: có totalQuantity/availableQuantity/maxQuantity; sku* = null.
 */
@Data
@Builder
public class EligibleRepairItemResponse {
    private ManagementType managementType;
    private UUID equipmentId;
    private String equipmentName;

    private UUID skuId;
    private String skuCode;
    private SkuStatus status;

    private Integer totalQuantity;
    private Integer availableQuantity;
    /** Số lượng tối đa admin có thể gắn vào phiếu (MVP = totalQuantity). */
    private Integer maxQuantity;
}
