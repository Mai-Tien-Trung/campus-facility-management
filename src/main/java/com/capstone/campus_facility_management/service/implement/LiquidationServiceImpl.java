package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.response.sale.LiquidationRecordResponse;
import com.capstone.campus_facility_management.dto.response.sale.PendingQuantityLiquidationResponse;
import com.capstone.campus_facility_management.dto.response.sale.PendingSerialLiquidationResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.LiquidationRecord;
import com.capstone.campus_facility_management.entity.SaleTicket;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.LiquidationRecordRepository;
import com.capstone.campus_facility_management.repository.SaleTicketRepository;
import com.capstone.campus_facility_management.service.LiquidationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LiquidationServiceImpl implements LiquidationService {

    private final EquipmentSkuRepository equipmentSkuRepository;
    private final EquipmentRepository equipmentRepository;
    private final LiquidationRecordRepository liquidationRecordRepository;
    private final SaleTicketRepository saleTicketRepository;

    @Override
    public Page<PendingSerialLiquidationResponse> getPendingSerial(String keyword, Pageable pageable) {
        return equipmentSkuRepository.findPendingSerialForLiquidation(normalizeKeyword(keyword), pageable)
                .map(sku -> PendingSerialLiquidationResponse.builder()
                        .skuId(sku.getId())
                        .skuCode(sku.getSkuCode())
                        .equipmentId(sku.getEquipment().getId())
                        .equipmentName(sku.getEquipment().getName())
                        .status(sku.getStatus())
                        .build());
    }

    @Override
    public Page<PendingQuantityLiquidationResponse> getPendingQuantity(String keyword, Pageable pageable) {
        return equipmentRepository.findPendingQuantityForLiquidation(normalizeKeyword(keyword), pageable)
                .map(e -> PendingQuantityLiquidationResponse.builder()
                        .equipmentId(e.getId())
                        .equipmentName(e.getName())
                        .totalQuantity(e.getTotalQuantity())
                        .availableQuantity(e.getAvailableQuantity())
                        .forSaleQuantity(e.getForSaleQuantity())
                        .build());
    }

    @Override
    public Page<LiquidationRecordResponse> getRecords(
            String keyword, OffsetDateTime from, OffsetDateTime to, Pageable pageable) {

        Page<LiquidationRecord> page = liquidationRecordRepository.search(
                normalizeKeyword(keyword), from, to, pageable);

        Set<UUID> ticketIds = page.getContent().stream()
                .map(LiquidationRecord::getSaleTicketId)
                .collect(Collectors.toSet());
        Map<UUID, SaleTicket> ticketsById = saleTicketRepository.findAllById(ticketIds).stream()
                .collect(Collectors.toMap(SaleTicket::getId, Function.identity()));

        Set<UUID> equipmentIds = page.getContent().stream()
                .map(LiquidationRecord::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, String> equipmentNames = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        return page.map(r -> {
            SaleTicket ticket = ticketsById.get(r.getSaleTicketId());
            return LiquidationRecordResponse.builder()
                    .id(r.getId())
                    .saleTicketId(r.getSaleTicketId())
                    .saleTicketCode(ticket != null ? ticket.getTicketCode() : null)
                    .saleTicketItemId(r.getSaleTicketItemId())
                    .managementType(r.getManagementType())
                    .equipmentId(r.getEquipmentId())
                    .equipmentName(equipmentNames.get(r.getEquipmentId()))
                    .skuId(r.getSkuId())
                    .skuCode(r.getSkuCode())
                    .quantity(r.getQuantity())
                    .salePrice(r.getSalePrice())
                    .buyer(r.getBuyer())
                    .soldAt(r.getSoldAt())
                    .notes(r.getNotes())
                    .createdBy(r.getCreatedBy())
                    .createdAt(r.getCreatedAt())
                    .build();
        });
    }

    private static String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
