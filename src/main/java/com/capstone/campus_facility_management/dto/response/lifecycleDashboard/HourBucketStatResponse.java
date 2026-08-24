package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HourBucketStatResponse {
    /** Inclusive hour of day in Asia/Ho_Chi_Minh, 0–23. */
    private int startHour;
    /** Exclusive hour of day, 1–24. */
    private int endHour;
    /** e.g. "08:00 – 10:00". */
    private String periodLabel;
    private long requestCount;
    private long unitCount;
}
