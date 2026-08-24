package com.capstone.campus_facility_management.dto.request.sale;

import jakarta.validation.constraints.DecimalMin;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class UpdateSaleTicketItemRequest {

    @DecimalMin(value = "0", message = "lineSalePrice phải >= 0")
    private BigDecimal lineSalePrice;
}
