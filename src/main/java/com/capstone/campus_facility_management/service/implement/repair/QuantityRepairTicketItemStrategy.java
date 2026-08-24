package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.RepairTicketItem;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.RepairTicketItemRepository;
import com.capstone.campus_facility_management.service.implement.EquipmentServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class QuantityRepairTicketItemStrategy implements RepairTicketItemAddStrategy {

    private final EquipmentRepository equipmentRepository;
    private final RepairTicketItemRepository repairTicketItemRepository;

    @Override
    public ManagementType supports() {
        return ManagementType.BY_QUANTITY;
    }

    @Override
    public List<RepairTicketItem> buildItems(UUID ticketId, AddRepairTicketItemsRequest request) {
        Map<UUID, Integer> quantityByEquipment = mergeQuantityItems(request.getQuantityItems());
        if (quantityByEquipment.isEmpty()) {
            return List.of();
        }

        List<UUID> equipmentIds = new ArrayList<>(quantityByEquipment.keySet());
        List<Equipment> equipments = equipmentRepository.findAllById(equipmentIds);
        Map<UUID, Equipment> byId = equipments.stream()
                .collect(Collectors.toMap(Equipment::getId, Function.identity()));

        List<UUID> missing = equipmentIds.stream()
                .filter(id -> !byId.containsKey(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy thiết bị: " + missing);
        }

        for (UUID equipmentId : equipmentIds) {
            Equipment equipment = byId.get(equipmentId);
            if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
                throw new BadRequestException(
                        "Thiết bị " + equipment.getName() + " không phải BY_QUANTITY.");
            }
            int qty = quantityByEquipment.get(equipmentId);
            if (qty < 1) {
                throw new BadRequestException(
                        "Số lượng phải >= 1 cho thiết bị " + equipment.getName() + ".");
            }
            int repairablePool = EquipmentServiceImpl.computeRepairablePool(equipment);
            if (qty > repairablePool) {
                throw new BadRequestException(
                        "Số lượng vượt quá pool sửa chữa của " + equipment.getName()
                                + " (tối đa " + repairablePool + ").");
            }
        }

        List<UUID> alreadyOnTicket =
                repairTicketItemRepository.findQuantityEquipmentIdsOnActiveTickets(equipmentIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "Thiết bị BY_QUANTITY đã thuộc phiếu sửa chữa OPEN/IN_REPAIR: "
                            + alreadyOnTicket);
        }

        List<RepairTicketItem> items = new ArrayList<>(equipmentIds.size());
        for (UUID equipmentId : equipmentIds) {
            items.add(RepairTicketItem.builder()
                    .ticketId(ticketId)
                    .equipmentId(equipmentId)
                    .managementType(ManagementType.BY_QUANTITY)
                    .skuId(null)
                    .skuCode(null)
                    .quantity(quantityByEquipment.get(equipmentId))
                    .build());
        }
        return items;
    }

    private static Map<UUID, Integer> mergeQuantityItems(
            List<AddRepairTicketItemsRequest.QuantityItem> quantityItems) {
        Map<UUID, Integer> merged = new LinkedHashMap<>();
        if (quantityItems == null) {
            return merged;
        }
        for (AddRepairTicketItemsRequest.QuantityItem item : quantityItems) {
            if (item == null || item.getEquipmentId() == null) {
                continue;
            }
            merged.merge(item.getEquipmentId(), item.getQuantity(), Integer::sum);
        }
        return merged;
    }
}
