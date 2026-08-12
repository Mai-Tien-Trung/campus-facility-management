package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionReportResponse {

    private UUID sessionId;
    private AuditSessionResponse session;
    private OffsetDateTime generatedAt;

    private Integer totalEquipments;
    private Integer matchedEquipmentCount;
    private Integer shortageEquipmentCount;
    private Integer surplusEquipmentCount;
    private Integer reviewEquipmentCount;
    private Integer notImportedEquipmentCount;

    private Integer totalExpectedQuantity;
    private Integer totalCountedQuantity;
    private Integer totalVariance;
    private Integer scanIssueCount;

    private AuditSessionScanSummaryResponse scanSummary;
    private List<AuditSessionEquipmentReportResponse> equipments;
}
