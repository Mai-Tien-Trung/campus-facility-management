package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionEquipmentReportResponse {

    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;
    private List<UUID> auditSessionItemIds;

    private Integer systemTotalQuantity;
    private Integer activeBorrowedQuantity;
    private Integer activeExportedQuantity;
    private Integer excludedFromWarehouseQuantity;
    private Integer expectedInWarehouse;
    private Integer countedQuantity;
    private Integer variance;

    private Integer rawScanRows;
    private Integer validCount;
    private Integer duplicateScanCount;
    private Integer missingCount;
    private Integer scanIssueCount;
    private Integer autoConfirmedCount;

    private String status;
    private Boolean requiresConfirmation;

    private List<AuditSessionBorrowExplanationResponse> borrowExplanations;
    private List<AuditSessionBatchBreakdownResponse> batchBreakdown;
    private String batchConclusionMode;
}
