package com.capstone.campus_facility_management.dto.response.sale;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class PendingQuantityLiquidationResponse {
    private UUID equipmentId;
    private String equipmentName;
    private int totalQuantity;
    private int availableQuantity;
    private int forSaleQuantity;
}
