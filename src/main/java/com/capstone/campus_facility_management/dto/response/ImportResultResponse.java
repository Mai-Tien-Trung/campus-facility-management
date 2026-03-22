package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ImportResultResponse {

    private int totalRows;
    private int successCount;
    private int skippedCount;
    private int failedCount;
    private List<ImportRowResult> skipped;
    private List<ImportRowResult> failed;

    @Data
    @Builder
    public static class ImportRowResult {
        private int row;
        private String email;
        private String reason;
    }
}