package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.entity.RepairTicket;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.RepairTicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RepairTicketAccessGuard {

    private final RepairTicketRepository repairTicketRepository;

    public RepairTicket requireTicket(UUID ticketId) {
        return repairTicketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy phiếu sửa chữa: " + ticketId));
    }

    public RepairTicket requireOpenTicket(UUID ticketId) {
        RepairTicket ticket = requireTicket(ticketId);
        assertOpen(ticket);
        return ticket;
    }

    public void assertOpen(RepairTicket ticket) {
        if (ticket.getStatus() != RepairTicketStatus.OPEN) {
            throw new BadRequestException(
                    "Chỉ được chỉnh sửa item khi phiếu đang OPEN. Status hiện tại: "
                            + ticket.getStatus());
        }
    }
}
