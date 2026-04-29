package com.capstone.campus_facility_management.dto.request;

import lombok.Data;
import java.util.Map;

@Data
public class AiAnalyzeRequest {
    // Nhận trực tiếp một object JSON bất kỳ từ kết quả /equipments/stats
    private Map<String, Object> stats;
}
