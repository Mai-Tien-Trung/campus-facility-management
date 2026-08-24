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
public class LifecycleDashboardResponse {
    private OffsetDateTime from;
    private OffsetDateTime to;
    private String granularity;
    private BorrowDashboardStats borrow;
    private RepairDashboardStats repair;
    private SaleDashboardStats sale;
}
