package com.capstone.campus_facility_management.dto.response.handover;

import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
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
        /** OVERDUE, RETURNING, BORROWED — trạng thái đơn đang giữ thiết bị. */
        private String blockingOverdueStatus;
        private OffsetDateTime blockingOverdueExpectedReturnDate;
        private String blockingOverdueBorrowerName;
        private String blockingOverdueBorrowerEmail;
        private String blockingOverdueBorrowerPhoneNumber;
        private Integer remainingInWindow;
        private Integer unmetQuantity;
        /** Physical warehouse stock at eligibility check time. */
        private Integer warehouseAvailableQuantity;
    }
}
