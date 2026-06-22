package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import lombok.Builder;
import lombok.Value;

import java.time.OffsetDateTime;
import java.util.UUID;

@Value
@Builder
public class WarrantyFilter {
    WarrantyViewMode viewMode;
    WarrantyStatus status;
    OffsetDateTime warrantyFrom;
    OffsetDateTime warrantyTo;
    UUID equipmentId;
    UUID categoryId;
    UUID brandId;
    ManagementType managementType;
    UUID batchId;
    String supplier;
    String keyword;
    int expiringWithinDays;
}
