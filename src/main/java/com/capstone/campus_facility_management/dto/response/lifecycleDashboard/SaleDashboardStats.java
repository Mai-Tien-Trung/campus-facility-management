package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SaleDashboardStats {
    private long pendingSerialUnits;
    private long pendingQuantityUnits;
    private long openTickets;
    private long completedTicketsInRange;
    private long soldUnits;
    private BigDecimal revenue;
    /** Sum of sale_price on every liquidation record (completed sales), all time. */
    private BigDecimal totalRevenue;

    @Builder.Default
    private List<ForSaleAgingResponse> aging = new ArrayList<>();
    @Builder.Default
    private List<EquipmentSoldStatResponse> mostSold = new ArrayList<>();
    @Builder.Default
    private List<SoldRecordSummaryResponse> recentSold = new ArrayList<>();
    @Builder.Default
    private List<TimeBucketStatResponse> trend = new ArrayList<>();
}
