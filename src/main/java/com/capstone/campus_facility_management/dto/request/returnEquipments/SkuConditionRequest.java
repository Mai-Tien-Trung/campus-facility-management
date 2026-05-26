package com.capstone.campus_facility_management.dto.request.returnEquipments;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Represents the condition of a single SKU when it is returned or confirmed.
 * Shared by {@link ReturnEquipmentRequest} (user flow) and
 * {@link ConfirmReturnDetailRequest} (admin flow).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkuConditionRequest {

    @NotNull(message = "skuId không được để trống.")
    private UUID skuId;

    @NotNull(message = "condition không được để trống.")
    private ItemCondition condition;
}
