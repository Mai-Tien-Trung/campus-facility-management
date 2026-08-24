package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentSoldStatResponse {
    private UUID equipmentId;
    private String equipmentName;
    private String categoryName;
    private long unitCount;
    private BigDecimal revenue;
}
