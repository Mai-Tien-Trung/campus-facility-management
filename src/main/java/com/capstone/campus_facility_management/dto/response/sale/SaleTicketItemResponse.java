package com.capstone.campus_facility_management.dto.response.sale;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class SaleTicketItemResponse {
    private UUID id;
    private UUID ticketId;
    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;
    private UUID skuId;
    private String skuCode;
    private int quantity;
    private BigDecimal lineSalePrice;
    private SkuStatus skuStatus;
    private Integer equipmentForSaleQuantity;
    private OffsetDateTime createdAt;
}
