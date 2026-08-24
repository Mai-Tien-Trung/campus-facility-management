package com.capstone.campus_facility_management.dto.response.sale;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class EligibleSaleItemResponse {
    private ManagementType managementType;
    private UUID equipmentId;
    private String equipmentName;
    private UUID skuId;
    private String skuCode;
    private SkuStatus status;
    private Integer totalQuantity;
    private Integer availableQuantity;
    private Integer forSaleQuantity;
    private Integer maxQuantity;
}
