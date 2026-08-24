package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.RepairTicketItem;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.RepairTicketItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class SerialRepairTicketItemStrategy implements RepairTicketItemAddStrategy {

    private final EquipmentSkuRepository equipmentSkuRepository;
    private final RepairTicketItemRepository repairTicketItemRepository;

    @Override
    public ManagementType supports() {
        return ManagementType.BY_SERIAL;
    }

    @Override
    public List<RepairTicketItem> buildItems(UUID ticketId, AddRepairTicketItemsRequest request) {
        List<UUID> skuIds = dedupePreserveOrder(request.getSkuIds());
        if (skuIds.isEmpty()) {
            return List.of();
        }

        List<EquipmentSku> skus = equipmentSkuRepository.findAllById(skuIds);
        Map<UUID, EquipmentSku> skuById = skus.stream()
                .collect(Collectors.toMap(EquipmentSku::getId, Function.identity()));

        List<UUID> missing = skuIds.stream()
                .filter(id -> !skuById.containsKey(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy SKU: " + missing);
        }

        List<UUID> notDamaged = skuIds.stream()
                .filter(id -> skuById.get(id).getStatus() != SkuStatus.DAMAGED)
                .toList();
        if (!notDamaged.isEmpty()) {
            throw new BadRequestException(
                    "Chỉ được thêm SKU ở trạng thái DAMAGED. Không hợp lệ: " + notDamaged);
        }

        List<UUID> alreadyOnTicket =
                repairTicketItemRepository.findSkuIdsOnOpenTickets(skuIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "SKU đã thuộc phiếu sửa chữa OPEN khác hoặc phiếu này: " + alreadyOnTicket);
        }

        List<RepairTicketItem> items = new ArrayList<>(skuIds.size());
        for (UUID skuId : skuIds) {
            EquipmentSku sku = skuById.get(skuId);
            items.add(RepairTicketItem.builder()
                    .ticketId(ticketId)
                    .equipmentId(sku.getEquipment().getId())
                    .managementType(ManagementType.BY_SERIAL)
                    .skuId(sku.getId())
                    .skuCode(sku.getSkuCode())
                    .quantity(1)
                    .build());
        }
        return items;
    }

    private static List<UUID> dedupePreserveOrder(List<UUID> skuIds) {
        if (skuIds == null) {
            return List.of();
        }
        Set<UUID> seen = new LinkedHashSet<>();
        for (UUID id : skuIds) {
            if (id != null) {
                seen.add(id);
            }
        }
        return new ArrayList<>(seen);
    }
}
