package com.capstone.campus_facility_management.dto.request.sale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
public class AddSaleTicketItemsRequest {

    private List<UUID> skuIds = new ArrayList<>();

    @Valid
    private List<SerialItem> serialItems = new ArrayList<>();

    @Valid
    private List<QuantityItem> quantityItems = new ArrayList<>();

    @Data
    public static class SerialItem {

        @NotNull(message = "skuId không được để trống")
        private UUID skuId;

        @DecimalMin(value = "0", message = "lineSalePrice phải >= 0")
        private BigDecimal lineSalePrice;
    }

    @Data
    public static class QuantityItem {

        @NotNull(message = "equipmentId không được để trống")
        private UUID equipmentId;

        @Min(value = 1, message = "Số lượng phải >= 1")
        private int quantity;

        @DecimalMin(value = "0", message = "lineSalePrice phải >= 0")
        private BigDecimal lineSalePrice;
    }
}
