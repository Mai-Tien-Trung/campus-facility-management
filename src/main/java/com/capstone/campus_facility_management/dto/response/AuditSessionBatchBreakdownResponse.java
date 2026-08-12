package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionBatchBreakdownResponse {

    private UUID batchId;
    private String batchCode;
    private Integer scannedQuantity;
    private OffsetDateTime warrantyStartedAt;
    private OffsetDateTime warrantyExpiresAt;
    private String contractNumber;
    private String supplier;
    private String note;

    /**
     * REFERENCE_ONLY: lô chỉ giúp tra bảo hành/nguồn nhập, không dùng để kết luận thiếu đủ chính thức.
     */
    private String conclusionMode;
}
