package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiInventoryRiskItemResponse {
    private UUID equipmentId;
    private String equipmentName;
    private String categoryName;
    private String brandName;
    private ManagementType managementType;
    private int totalQuantity;
    private int availableQuantity;
    private int unavailableQuantity;
    private double availabilityRate;
    private OffsetDateTime lastAuditedAt;
    private String reason;
}
