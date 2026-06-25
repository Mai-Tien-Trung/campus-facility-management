package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.AiAnalyzeRequest;
import com.capstone.campus_facility_management.dto.request.AiInventoryInsightRequest;
import com.capstone.campus_facility_management.dto.request.AiWarrantyInsightRequest;
import com.capstone.campus_facility_management.dto.response.AiInventoryInsightResponse;
import com.capstone.campus_facility_management.dto.response.AiWarrantyInsightResponse;

public interface AiService {
    String analyzeWarehouseStats(AiAnalyzeRequest request);

    AiWarrantyInsightResponse generateWarrantyInsights(AiWarrantyInsightRequest request);

    AiInventoryInsightResponse generateInventoryInsights(AiInventoryInsightRequest request);
}
