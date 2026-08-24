package com.capstone.campus_facility_management.dto.response.sale;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class LiquidationRecordResponse {
    private UUID id;
    private UUID saleTicketId;
    private String saleTicketCode;
    private UUID saleTicketItemId;
    private ManagementType managementType;
    private UUID equipmentId;
    private String equipmentName;
    private UUID skuId;
    private String skuCode;
    private int quantity;
    private BigDecimal salePrice;
    private String buyer;
    private OffsetDateTime soldAt;
    private String notes;
    private UUID createdBy;
    private OffsetDateTime createdAt;
}
