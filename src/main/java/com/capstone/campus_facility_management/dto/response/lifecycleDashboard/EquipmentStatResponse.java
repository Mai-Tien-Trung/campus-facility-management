package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentStatResponse {
    private UUID equipmentId;
    private String equipmentName;
    private String categoryName;
    private long requestCount;
    private long unitCount;
}
