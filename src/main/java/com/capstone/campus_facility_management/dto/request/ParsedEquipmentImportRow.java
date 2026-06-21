package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@Builder
public class ParsedEquipmentImportRow {
    private int rowNumber;
    private String equipmentName;
    private String categoryName;
    private String brandName;
    private ManagementType managementType;
    private Integer quantity;
    private OffsetDateTime warrantyStartedAt;
    private OffsetDateTime warrantyExpiresAt;
    private String contractNumber;
    private String supplier;
    private String note;
    private String description;
    private String validationError;
}
