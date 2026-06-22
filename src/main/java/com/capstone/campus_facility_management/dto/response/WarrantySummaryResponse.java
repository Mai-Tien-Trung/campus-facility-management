package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class WarrantySummaryResponse {
    long active;
    long expiringSoon;
    long expired;
    long unconfigured;
    long total;
    int expiringWithinDays;
}
