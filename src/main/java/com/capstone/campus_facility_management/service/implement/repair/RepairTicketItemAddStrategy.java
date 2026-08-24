package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.entity.RepairTicketItem;

import java.util.List;
import java.util.UUID;

/**
 * Strategy for building repair ticket line items that differ between BY_SERIAL and BY_QUANTITY.
 */
public interface RepairTicketItemAddStrategy {

    ManagementType supports();

    List<RepairTicketItem> buildItems(UUID ticketId, AddRepairTicketItemsRequest request);
}
