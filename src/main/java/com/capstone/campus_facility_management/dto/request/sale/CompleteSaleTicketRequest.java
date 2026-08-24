package com.capstone.campus_facility_management.dto.request.sale;

import jakarta.validation.constraints.DecimalMin;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
public class CompleteSaleTicketRequest {

    private String buyer;

    private OffsetDateTime soldAt;

    @DecimalMin(value = "0", message = "totalSalePrice phải >= 0")
    private BigDecimal totalSalePrice;

    private String notes;
}
