package com.capstone.campus_facility_management.dto.response.lifecycleDashboard;

import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RepairQueueItemResponse {
    private UUID id;
    private String ticketCode;
    private String title;
    private RepairTicketStatus status;
    private RepairTicketPriority priority;
    private OffsetDateTime createdAt;
}
