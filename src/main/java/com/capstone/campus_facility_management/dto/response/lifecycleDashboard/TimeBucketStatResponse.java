package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TimeBucketStatResponse {
    private String periodLabel;
    private OffsetDateTime periodStart;
    private long requestCount;
    private long unitCount;
}
