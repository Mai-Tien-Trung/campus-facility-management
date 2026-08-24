package com.capstone.campus_facility_management.dto.response.sale;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class PendingSerialLiquidationResponse {
    private UUID skuId;
    private String skuCode;
    private UUID equipmentId;
    private String equipmentName;
    private SkuStatus status;
}
