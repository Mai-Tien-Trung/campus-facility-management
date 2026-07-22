package com.capstone.campus_facility_management.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ImportBatchResponse {
    private UUID id;
    private String batchCode;
    private int quantity;
    private int usableQuantity;
    private int lostQuantity;
    private OffsetDateTime warrantyExpiresAt;
    private OffsetDateTime warrantyStartedAt;
    private String contractNumber;
    private String supplier;
    private String note;
    private String importedByName;
    private OffsetDateTime createdAt;
}
