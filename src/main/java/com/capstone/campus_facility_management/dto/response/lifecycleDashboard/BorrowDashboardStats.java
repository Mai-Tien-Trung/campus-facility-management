package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowDashboardStats {
    /** Fulfilled requests in the selected range (BORROWED / RETURNING / RETURNED / OVERDUE). */
    private long totalRequests;
    private long totalUnits;
    private long requestsToday;
    private long requestsThisWeek;
    private long requestsThisMonth;
    private long pendingRequests;
    private long overdueRequests;

    @Builder.Default
    private List<EquipmentStatResponse> mostBorrowed = new ArrayList<>();
    @Builder.Default
    private List<EquipmentStatResponse> leastBorrowed = new ArrayList<>();
    @Builder.Default
    private List<TimeBucketStatResponse> trend = new ArrayList<>();

    private TimeBucketStatResponse peakDay;
    private TimeBucketStatResponse peakWeek;
    private TimeBucketStatResponse peakMonth;
    /** Peak bucket for the selected granularity (DAY / WEEK / MONTH). */
    private TimeBucketStatResponse peakPeriod;

    /** 24 clock-hour buckets of borrow start time (Asia/Ho_Chi_Minh). */
    @Builder.Default
    private List<HourBucketStatResponse> hourOfDay = new ArrayList<>();
    /** Busiest consecutive 2-hour window of borrow start times. */
    private HourBucketStatResponse peakHourWindow;
}
