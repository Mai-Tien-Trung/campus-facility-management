package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SoldRecordSummaryResponse {
    private UUID saleTicketId;
    private String buyer;
    private int quantity;
    private BigDecimal salePrice;
    private OffsetDateTime soldAt;
}
