package com.capstone.campus_facility_management.dto.response.handover;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;

/**
 * Admin — khả năng bàn giao từ kho cho đơn APPROVED khi có đơn OVERDUE liên quan.
 */
@Data
@Builder
public class WarehouseHandoverEligibilityResponse {

    private UUID borrowRequestId;
    private boolean canConfirmFromWarehouse;
    private String blockReason;

    private List<LineEligibility> lines;

    @Data
    @Builder
    public static class LineEligibility {
        private UUID detailId;
        private String equipmentName;
        private boolean canConfirmFromWarehouse;
        private String reason;
        private UUID blockingOverdueBorrowId;
        private String blockingOverdueEventPurpose;
        private Integer remainingInWindow;
        private Integer unmetQuantity;
    }
}
