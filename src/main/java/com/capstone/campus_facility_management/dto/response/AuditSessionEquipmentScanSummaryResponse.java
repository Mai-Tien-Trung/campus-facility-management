package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionEquipmentScanSummaryResponse {

    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;
    private List<UUID> auditSessionItemIds;

    /**
     * BY_QUANTITY: số dự kiến có trong kho.
     * BY_SERIAL: tổng SKU trong phiên, bao gồm SKU auto-confirmed.
     */
    private Integer expectedQuantity;

    /**
     * BY_QUANTITY: số tem hợp lệ không trùng.
     * BY_SERIAL: SKU valid scan + SKU auto-confirmed.
     */
    private Integer countedQuantity;

    private Integer autoConfirmedCount;
    private Integer validCount;
    private Integer duplicateCount;
    private Integer missingCount;
    private Integer wrongBatchCount;
    private Integer outOfRangeCount;
    private Integer invalidFormatCount;
    private Integer invalidTypeCount;

    /**
     * MATCHED, SHORTAGE, SURPLUS, NEEDS_REVIEW, NOT_IMPORTED.
     */
    private String status;
}
