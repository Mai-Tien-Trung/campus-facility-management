package com.capstone.campus_facility_management.mapper;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import com.capstone.campus_facility_management.dto.response.repair.RepairTicketItemResponse;
import com.capstone.campus_facility_management.dto.response.repair.RepairTicketResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.RepairTicket;
import com.capstone.campus_facility_management.entity.RepairTicketItem;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class RepairTicketMapper {

    private final EquipmentRepository equipmentRepository;

    public RepairTicketResponse toResponse(
            RepairTicket ticket,
            List<RepairTicketItemResponse> items,
            long itemCount) {
        return RepairTicketResponse.builder()
                .id(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .title(ticket.getTitle())
                .notes(ticket.getNotes())
                .status(ticket.getStatus())
                .createdBy(ticket.getCreatedBy())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
                .itemCount(itemCount)
                .items(items)
                .build();
    }

    public RepairTicketResponse toDetailResponse(RepairTicket ticket, List<RepairTicketItem> items) {
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    public List<RepairTicketItemResponse> toItemResponses(List<RepairTicketItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Set<java.util.UUID> equipmentIds = items.stream()
                .map(RepairTicketItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<java.util.UUID, String> equipmentNames = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        return items.stream()
                .map(item -> RepairTicketItemResponse.builder()
                        .id(item.getId())
                        .ticketId(item.getTicketId())
                        .equipmentId(item.getEquipmentId())
                        .equipmentName(equipmentNames.get(item.getEquipmentId()))
                        .managementType(item.getManagementType())
                        .skuId(item.getSkuId())
                        .skuCode(item.getSkuCode())
                        .quantity(item.getQuantity())
                        .createdAt(item.getCreatedAt())
                        .build())
                .toList();
    }

    public EligibleRepairItemResponse toEligibleSerialResponse(EquipmentSku sku) {
        Equipment equipment = sku.getEquipment();
        return EligibleRepairItemResponse.builder()
                .managementType(ManagementType.BY_SERIAL)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .skuId(sku.getId())
                .skuCode(sku.getSkuCode())
                .status(sku.getStatus())
                .build();
    }

    public EligibleRepairItemResponse toEligibleQuantityResponse(Equipment equipment) {
        int damaged = equipment.getTotalQuantity() - equipment.getAvailableQuantity();
        return EligibleRepairItemResponse.builder()
                .managementType(ManagementType.BY_QUANTITY)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .totalQuantity(equipment.getTotalQuantity())
                .availableQuantity(equipment.getAvailableQuantity())
                .maxQuantity(Math.max(0, damaged))
                .build();
    }
}
