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
public class RepairDashboardStats {
    private long openTickets;
    private long inRepairTickets;
    private long closedTickets;
    private long repairedUnits;
    private long unrepairableUnits;
    private double successRate;
    private Double averageCloseDays;

    @Builder.Default
    private List<EquipmentStatResponse> mostUnrepairable = new ArrayList<>();
    @Builder.Default
    private List<RepairQueueItemResponse> highPriorityOpen = new ArrayList<>();
    @Builder.Default
    private List<TimeBucketStatResponse> trend = new ArrayList<>();
}
