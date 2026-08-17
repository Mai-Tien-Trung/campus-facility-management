package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.repair.CreateRepairTicketRequest;
import com.capstone.campus_facility_management.dto.request.repair.UpdateRepairTicketRequest;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import com.capstone.campus_facility_management.dto.response.repair.RepairTicketResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Admin-facing repair ticket operations (OPEN tickets + DAMAGED SKU / BY_QUANTITY lines).
 */
public interface RepairTicketService {

    RepairTicketResponse createTicket(CreateRepairTicketRequest request, UUID adminId);

    Page<RepairTicketResponse> getTickets(String keyword, Pageable pageable);

    RepairTicketResponse getTicketDetail(UUID ticketId);

    /**
     * Picker items.
     *
     * @param managementType {@code BY_SERIAL} (default) hoặc {@code BY_QUANTITY}
     */
    Page<EligibleRepairItemResponse> getEligibleItems(
            ManagementType managementType, String keyword, Pageable pageable);

    RepairTicketResponse addItems(UUID ticketId, AddRepairTicketItemsRequest request);

    RepairTicketResponse removeItem(UUID ticketId, UUID itemId);

    /** Cập nhật tên và ghi chú — chỉ khi phiếu OPEN. */
    RepairTicketResponse updateTicket(UUID ticketId, UpdateRepairTicketRequest request);

    /** Soft-delete phiếu — chỉ khi phiếu OPEN. */
    void deleteTicket(UUID ticketId);
}
