package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BulkImportRowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class BulkImportRowResult {
    private int rowNumber;
    private String equipmentName;
    private String categoryName;
    private String brandName;
    private ManagementType managementType;
    private Integer quantity;
    private BulkImportRowStatus status;
    private String message;
}
