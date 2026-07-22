package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.AuditScanResult;
import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionScanResultResponse {

    private UUID id;
    private UUID auditSessionItemId;
    private UUID equipmentId;
    private String equipmentName;
    private String labelNo;
    private String labelCode;
    private AuditScanResult scanResult;
    private OffsetDateTime scannedAt;
}
