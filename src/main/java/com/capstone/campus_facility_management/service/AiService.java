package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.AiAnalyzeRequest;

public interface AiService {
    String analyzeWarehouseStats(AiAnalyzeRequest request);
}
