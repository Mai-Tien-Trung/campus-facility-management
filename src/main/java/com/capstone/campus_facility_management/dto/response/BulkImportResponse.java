package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class BulkImportResponse {
    private boolean preview;
    private int totalRows;
    private int successRows;
    private int failedRows;
    private List<BulkImportRowResult> rows;
}
