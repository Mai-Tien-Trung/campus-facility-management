package com.capstone.campus_facility_management.dto.response.repair;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class EligibleRepairSkuResponse {
    private UUID skuId;
    private String skuCode;
    private UUID equipmentId;
    private String equipmentName;
    private SkuStatus status;
}
