package com.capstone.campus_facility_management.dto.response.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class RepairTicketItemResponse {
    private UUID id;
    private UUID ticketId;
    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;
    private UUID skuId;
    private String skuCode;
    private int quantity;
    private OffsetDateTime createdAt;
}
