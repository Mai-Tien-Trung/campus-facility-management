package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiWarrantyPriorityItemResponse {
    private WarrantyViewMode viewMode;
    private String equipmentName;
    private String categoryName;
    private String brandName;
    private String batchCode;
    private String skuCode;
    private SkuStatus skuStatus;
    private int quantity;
    private OffsetDateTime warrantyExpiresAt;
    private WarrantyStatus warrantyStatus;
    private Long remainingDays;
    private String supplier;
    private String contractNumber;
}
