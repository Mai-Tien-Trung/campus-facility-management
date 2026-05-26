package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Response for a single SKU assigned to a borrow detail line (BY_SERIAL equipment).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowAssignedSkuResponse {

    private UUID id;
    private UUID equipmentSkuId;
    private String skuCode;
    private ItemCondition returnCondition;
}
