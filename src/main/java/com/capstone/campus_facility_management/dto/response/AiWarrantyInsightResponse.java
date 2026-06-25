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
public class AiWarrantyInsightResponse {
    private String summary;
    private List<String> risks;
    private List<String> recommendations;
    private WarrantySummaryResponse warrantySummary;
    private List<AiWarrantyPriorityItemResponse> priorityItems;
    private boolean generatedByAi;
    private String disclaimer;
}
