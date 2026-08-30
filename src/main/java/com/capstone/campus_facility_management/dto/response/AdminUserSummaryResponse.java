package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AdminUserSummaryResponse {
    private long totalAccounts;
    private long userCount;
    private long adminCount;
    private long pendingSetupCount;
    private long activeCount;
    private long lockedCount;
}
