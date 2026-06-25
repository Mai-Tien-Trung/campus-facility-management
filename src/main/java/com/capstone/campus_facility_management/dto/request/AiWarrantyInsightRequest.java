package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiWarrantyInsightRequest {
    private Integer expiringWithinDays;
    private WarrantyViewMode viewMode;
    private WarrantyStatus status;
    private UUID equipmentId;
    private UUID categoryId;
    private UUID brandId;
    private ManagementType managementType;
    private UUID batchId;
    private String supplier;
    private String keyword;
    private Integer limit;
}
