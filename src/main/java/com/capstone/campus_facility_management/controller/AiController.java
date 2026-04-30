package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.AiAnalyzeRequest;
import com.capstone.campus_facility_management.dto.response.AiAnalyzeResponse;
import com.capstone.campus_facility_management.service.AiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiService aiService;

    @PostMapping("/analyze-stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<ApiResponse<AiAnalyzeResponse>> analyzeStats(@RequestBody AiAnalyzeRequest request) {
        String analysisResult = aiService.analyzeWarehouseStats(request);
        
        AiAnalyzeResponse response = AiAnalyzeResponse.builder()
                .analysis(analysisResult)
                .build();
                
        return ResponseEntity.ok(ApiResponse.ok(response, "Analysis generated successfully."));
    }
}
