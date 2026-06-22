package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import lombok.Builder;
import lombok.Value;

import java.time.OffsetDateTime;
import java.util.UUID;

@Value
@Builder
public class WarrantyItemResponse {
    WarrantyViewMode viewMode;
    UUID equipmentId;
    String equipmentName;
    String equipmentImageUrl;
    UUID categoryId;
    String categoryName;
    UUID brandId;
    String brandName;
    ManagementType managementType;
    UUID batchId;
    String batchCode;
    UUID skuId;
    String skuCode;
    SkuStatus skuStatus;
    int quantity;
    OffsetDateTime warrantyStartedAt;
    OffsetDateTime warrantyExpiresAt;
    WarrantyStatus warrantyStatus;
    Long remainingDays;
    String supplier;
    String contractNumber;
}
