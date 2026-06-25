package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiInventoryInsightRequest {
    private UUID categoryId;
    private UUID brandId;
    private String keyword;
    private ManagementType managementType;
    private Integer limit;
}
