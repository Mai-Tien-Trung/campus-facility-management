package com.capstone.campus_facility_management.dto.response.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.RepairLineStatus;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class RepairTicketItemResponse {
    private UUID id;
    private UUID ticketId;
    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;
    private UUID skuId;
    private String skuCode;
    private int quantity;
    private RepairLineStatus lineStatus;
    private String repairNote;
    private UUID resolvedBy;
    private OffsetDateTime resolvedAt;
    /** Trạng thái SKU live từ DB (BY_SERIAL). */
    private SkuStatus skuStatus;
    /** BY_QUANTITY: snapshot available sau khi REPAIRED. */
    private Integer equipmentAvailableQuantity;
    /** BY_QUANTITY: snapshot for_sale sau khi UNREPAIRABLE. */
    private Integer equipmentForSaleQuantity;
    private OffsetDateTime createdAt;
}
