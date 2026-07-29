package com.capstone.campus_facility_management.dto.response.handover;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class HandoverSkuResponse {
    private UUID skuId;
    private String skuCode;
}
