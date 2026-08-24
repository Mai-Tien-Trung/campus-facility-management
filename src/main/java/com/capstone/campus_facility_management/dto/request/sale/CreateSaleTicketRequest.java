package com.capstone.campus_facility_management.dto.request.sale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
public class CreateSaleTicketRequest {

    @NotBlank(message = "title là bắt buộc")
    private String title;

    private String buyer;

    private OffsetDateTime soldAt;

    @DecimalMin(value = "0", message = "totalSalePrice phải >= 0")
    private BigDecimal totalSalePrice;

    private String notes;

    /** SKU FOR_SALE thêm ngay khi tạo — tùy chọn. */
    private List<UUID> skuIds = new ArrayList<>();

    @Valid
    private List<AddSaleTicketItemsRequest.SerialItem> serialItems = new ArrayList<>();

    @Valid
    private List<AddSaleTicketItemsRequest.QuantityItem> quantityItems = new ArrayList<>();
}
