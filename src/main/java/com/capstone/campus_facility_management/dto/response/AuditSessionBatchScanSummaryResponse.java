package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class AuditSessionBatchScanSummaryResponse {

    private UUID auditSessionItemId;
    private UUID equipmentId;
    private String equipmentName;
    private UUID batchId;
    private String batchCode;
    private Integer systemQuantity;
    private Integer batchQuantity;
    private Integer validCount;
    private Integer missingCount;
    private Integer countedQuantity;
}
