package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

/**
 * Một dòng trong phân bổ số lượng theo tình trạng khi trả thiết bị BY_QUANTITY.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuantityBreakdownResponse {

    private ItemCondition condition;
    private int quantity;
    /** TRUE = batch đang chờ admin xác nhận; FALSE = đã xác nhận trước đó. */
    @JsonProperty("pending")
    private boolean pending;
}
