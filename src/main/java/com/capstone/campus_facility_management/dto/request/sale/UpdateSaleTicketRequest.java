package com.capstone.campus_facility_management.dto.request.sale;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
public class UpdateSaleTicketRequest {

    @NotBlank(message = "title là bắt buộc")
    private String title;

    private String buyer;

    private OffsetDateTime soldAt;

    @DecimalMin(value = "0", message = "totalSalePrice phải >= 0")
    private BigDecimal totalSalePrice;

    private String notes;
}
