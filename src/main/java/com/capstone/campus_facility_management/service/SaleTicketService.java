package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import com.capstone.campus_facility_management.dto.request.sale.AddSaleTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.sale.CompleteSaleTicketRequest;
import com.capstone.campus_facility_management.dto.request.sale.CreateSaleTicketRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketItemRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketItemRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketRequest;
import com.capstone.campus_facility_management.dto.response.sale.EligibleSaleItemResponse;
import com.capstone.campus_facility_management.dto.response.sale.SaleTicketResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface SaleTicketService {

    SaleTicketResponse createTicket(CreateSaleTicketRequest request, UUID adminId);

    Page<SaleTicketResponse> getTickets(String keyword, SaleTicketStatus status, Pageable pageable);

    SaleTicketResponse getTicketDetail(UUID ticketId);

    Page<EligibleSaleItemResponse> getEligibleItems(
            ManagementType managementType, String keyword, Pageable pageable);

    SaleTicketResponse addItems(UUID ticketId, AddSaleTicketItemsRequest request);

    SaleTicketResponse removeItem(UUID ticketId, UUID itemId);

    SaleTicketResponse updateItem(UUID ticketId, UUID itemId, UpdateSaleTicketItemRequest request);

    SaleTicketResponse updateTicket(UUID ticketId, UpdateSaleTicketRequest request);

    void deleteTicket(UUID ticketId);

    SaleTicketResponse completeTicket(UUID ticketId, CompleteSaleTicketRequest request, UUID adminId);
}
