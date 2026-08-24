package com.capstone.campus_facility_management.dto.response.repair;

import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.common.enums.RepairVendorType;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class RepairTicketResponse {
    private UUID id;
    private String ticketCode;
    private String title;
    private String notes;
    private RepairTicketPriority priority;
    private String location;
    private OffsetDateTime expectedStartAt;
    private RepairVendorType vendorType;
    private String vendorName;
    private RepairTicketStatus status;
    private UUID createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private OffsetDateTime closedAt;
    private long itemCount;
    /** Populated on create/detail; empty or null on list. */
    private List<RepairTicketItemResponse> items;
}
