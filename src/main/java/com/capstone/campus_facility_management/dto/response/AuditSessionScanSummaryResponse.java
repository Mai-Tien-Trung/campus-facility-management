package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionScanSummaryResponse {

    private UUID sessionId;
    private int totalScannedRows;
    private int validCount;
    private int duplicateCount;
    private int missingCount;
    private int unknownCount;
    private int wrongBatchCount;
    private int outOfRangeCount;
    private int invalidFormatCount;
    private int invalidTypeCount;
    private int updatedItemCount;
    private List<AuditSessionBatchScanSummaryResponse> batches;
    private List<AuditSessionEquipmentScanSummaryResponse> equipments;
}
