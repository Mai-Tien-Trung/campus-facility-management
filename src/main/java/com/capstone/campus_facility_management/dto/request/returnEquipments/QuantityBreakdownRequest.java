package com.capstone.campus_facility_management.dto.request.returnEquipments;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * Một dòng phân bổ số lượng theo tình trạng khi trả thiết bị BY_QUANTITY.
 * Dùng chung cho cả user return flow và admin confirm-return flow.
 *
 * <p>Tập hợp các dòng này phải thoả: sum(quantity) = requestedQuantity của dòng thiết bị.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuantityBreakdownRequest {

    @NotNull(message = "condition không được để trống.")
    private ItemCondition condition;

    @Min(value = 1, message = "quantity phải >= 1.")
    private int quantity;
}
