package com.capstone.campus_facility_management.dto.request.repair;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class AddRepairTicketItemsRequest {

    /** SKU DAMAGED (BY_SERIAL). Có thể rỗng nếu chỉ thêm BY_QUANTITY. */
    private List<UUID> skuIds = new ArrayList<>();

    /** Dòng theo số lượng (BY_QUANTITY). */
    @Valid
    private List<QuantityItem> quantityItems = new ArrayList<>();

    @Getter
    @Setter
    public static class QuantityItem {

        @NotNull(message = "equipmentId không được để trống")
        private UUID equipmentId;

        @Min(value = 1, message = "Số lượng phải >= 1")
        private int quantity;
    }
}
