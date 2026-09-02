package com.capstone.campus_facility_management.service.implement.inventory;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.repository.BorrowDetailSkuRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class SerialInventoryStrategy implements InventoryReservationStrategy {

    private final EquipmentSkuRepository skuRepository;
    private final BorrowDetailSkuRepository borrowDetailSkuRepository;
    private final BorrowTimingProperties borrowTiming;

    @Override
    public ManagementType supports() {
        return ManagementType.BY_SERIAL;
    }

    @Override
    public void reserveOnConfirm(BorrowRequestDetail detail, Equipment equipment,
                                 OffsetDateTime borrowDate, OffsetDateTime returnDate, int qty) {
        if (detail.getAssignedSkus() != null && !detail.getAssignedSkus().isEmpty()) {
            log.info("BY_SERIAL confirm skipped FIFO — SKUs already assigned: detail={}", detail.getId());
            return;
        }
        List<EquipmentSku> candidates = findAndLockSkus(
                equipment.getId(), borrowDate, returnDate, qty, detail.getExcludedSkuIds());

        if (candidates.size() < qty) {
            throw new ConflictException(
                    "Không đủ thiết bị khả dụng trong khung giờ: " + equipment.getName()
                            + ". Còn: " + candidates.size() + ", cần: " + qty
                            + ". Vui lòng từ chối dòng này.");
        }

        int newlyReserved = 0;
        for (EquipmentSku sku : candidates) {
            if (sku.getStatus() == SkuStatus.AVAILABLE) {
                sku.setStatus(SkuStatus.RESERVED);
                newlyReserved++;
            }
            detail.getAssignedSkus().add(
                    BorrowDetailSku.builder()
                            .borrowRequestDetail(detail)
                            .equipmentSku(sku)
                            .build());
        }
        // availableQuantity decreases when admin hands over (markBorrowed), not on approve.
        log.info("BY_SERIAL confirmed (time-slot): equipment={}, assigned={}, newlyReserved={}",
                equipment.getId(), candidates.size(), newlyReserved);
    }

    @Override
    public void releaseDetail(BorrowRequestDetail detail, Equipment equipment) {
        int released = 0;
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            EquipmentSku sku = detailSku.getEquipmentSku();
            if (sku == null || sku.getStatus() != SkuStatus.RESERVED) {
                continue;
            }
            boolean otherReservation = borrowDetailSkuRepository
                    .existsOtherActiveConfirmedReservation(sku.getId(), detail.getId());
            if (!otherReservation) {
                sku.setStatus(SkuStatus.AVAILABLE);
                released++;
            }
        }
        // availableQuantity is never reduced before handover — nothing to restore here.
        log.info("BY_SERIAL releaseDetail: equipment={}, released={}", equipment.getId(), released);
    }

    @Override
    public void releaseOnReturn(BorrowRequestDetail detail, Equipment equipment) {
        int restored = 0;
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            EquipmentSku sku = detailSku.getEquipmentSku();
            if (sku == null) continue;
            // Early return: only release SKUs in the current confirmed batch
            if (detailSku.getReturnSubmittedAt() == null && !detailSku.isReturnConfirmedByAdmin()) {
                continue;
            }
            if (detailSku.isReturnConfirmedByAdmin()) {
                continue; // already released in a previous batch
            }
            ItemCondition cond = detailSku.getReturnCondition();
            if (cond == ItemCondition.DAMAGED) {
                sku.setStatus(SkuStatus.DAMAGED);
            } else if (cond == ItemCondition.LOST) {
                sku.setStatus(SkuStatus.LOST);
            } else {
                sku.setStatus(SkuStatus.AVAILABLE);
                restored++;
            }
        }
        if (restored > 0) {
            equipment.setAvailableQuantity(
                    Math.min(equipment.getTotalQuantity(), equipment.getAvailableQuantity() + restored));
        }
    }

    @Override
    public void markBorrowed(BorrowRequestDetail detail, Equipment equipment) {
        int leavingWarehouse = 0;
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            EquipmentSku sku = detailSku.getEquipmentSku();
            if (sku == null) continue;
            if (sku.getStatus() == SkuStatus.RESERVED) {
                sku.setStatus(SkuStatus.BORROWED);
                leavingWarehouse++;
            } else if (sku.getStatus() == SkuStatus.AVAILABLE) {
                sku.setStatus(SkuStatus.BORROWED);
                leavingWarehouse++;
            } else {
                throw new BadRequestException(
                        "Không thể bàn giao SKU \"" + sku.getSkuCode()
                                + "\" từ kho: thiết bị đang ở trạng thái " + sku.getStatus()
                                + " (không có trong kho). Vui lòng kiểm tra lại.");
            }
        }
        if (leavingWarehouse > 0) {
            int prev = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(Math.max(0, prev - leavingWarehouse));
            log.info("BY_SERIAL markBorrowed: equipment={}, units={}, availableQty {} → {}",
                    equipment.getId(), leavingWarehouse, prev, equipment.getAvailableQuantity());
        }
    }

    /**
     * Two-step SKU selection: native query finds IDs, then JPQL locks entities.
     */
    public List<EquipmentSku> findAndLockSkus(UUID equipmentId,
                                              OffsetDateTime borrowDate,
                                              OffsetDateTime returnDate,
                                              int quantity) {
        return findAndLockSkus(equipmentId, borrowDate, returnDate, quantity, List.of());
    }

    /**
     * Same FIFO window query as approve; skips {@code excludeIds} then takes the first {@code quantity}.
     */
    public List<EquipmentSku> findAndLockSkus(UUID equipmentId,
                                              OffsetDateTime borrowDate,
                                              OffsetDateTime returnDate,
                                              int quantity,
                                              List<UUID> excludeIds) {
        List<UUID> pool = skuRepository.findSkuIdsWithNoOverlappingReservation(
                equipmentId, borrowDate, returnDate, borrowTiming.turnoverBufferMinutes());
        java.util.Set<UUID> excluded = excludeIds == null
                ? java.util.Set.of()
                : new java.util.HashSet<>(excludeIds);
        List<UUID> skuIds = pool.stream()
                .filter(id -> !excluded.contains(id))
                .limit(quantity)
                .toList();
        if (skuIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, EquipmentSku> byId = skuRepository.findByIdIn(skuIds).stream()
                .collect(Collectors.toMap(EquipmentSku::getId, s -> s));
        List<EquipmentSku> ordered = new ArrayList<>(skuIds.size());
        for (UUID id : skuIds) {
            EquipmentSku sku = byId.get(id);
            if (sku != null) {
                ordered.add(sku);
            }
        }
        return ordered;
    }
}
