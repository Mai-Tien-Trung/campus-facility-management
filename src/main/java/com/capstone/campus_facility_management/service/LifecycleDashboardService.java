package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.DashboardGranularity;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.LifecycleDashboardResponse;

import java.time.OffsetDateTime;

public interface LifecycleDashboardService {

    /**
     * Admin overview of borrow, repair, and sale activity.
     * {@code from} inclusive, {@code to} exclusive. Null range defaults to the last 90 days
     * in Asia/Ho_Chi_Minh.
     */
    LifecycleDashboardResponse getDashboard(
            OffsetDateTime from,
            OffsetDateTime to,
            DashboardGranularity granularity,
            int limit);
}
