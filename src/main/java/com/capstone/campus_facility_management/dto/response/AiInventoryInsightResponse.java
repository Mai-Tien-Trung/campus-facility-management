package com.capstone.campus_facility_management.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiInventoryInsightResponse {
    private String summary;
    private List<String> risks;
    private List<String> recommendations;
    private InventoryStatsResponse inventoryStats;
    private List<AiInventoryRiskItemResponse> riskItems;
    private boolean generatedByAi;
    private String disclaimer;
}
