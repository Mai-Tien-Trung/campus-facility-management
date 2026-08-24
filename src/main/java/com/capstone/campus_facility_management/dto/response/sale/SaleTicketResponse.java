package com.capstone.campus_facility_management.dto.response.sale;

import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class SaleTicketResponse {
    private UUID id;
    private String ticketCode;
    private String title;
    private String buyer;
    private OffsetDateTime soldAt;
    private BigDecimal totalSalePrice;
    private String notes;
    private SaleTicketStatus status;
    private UUID createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private OffsetDateTime completedAt;
    private long itemCount;
    private List<SaleTicketItemResponse> items;
}
