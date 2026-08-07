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
import com.capstone.campus_facility_management.repository.BorrowDetailSkuRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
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

    @Override
    public ManagementType supports() {
        return ManagementType.BY_SERIAL;
    }

    @Override
    public void reserveOnConfirm(BorrowRequestDetail detail, Equipment equipment,
                                 OffsetDateTime borrowDate, OffsetDateTime returnDate, int qty) {
        List<EquipmentSku> candidates = findAndLockSkus(equipment.getId(), borrowDate, returnDate, qty);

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
        if (newlyReserved > 0) {
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() - newlyReserved);
        }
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
        if (released > 0) {
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() + released);
        }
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
                // SKU was RESERVED → availableQuantity already decremented at reservation time.
                // No further availableQuantity change needed; just mark the physical unit as unusable.
                sku.setStatus(SkuStatus.DAMAGED);
            } else if (cond == ItemCondition.LOST) {
                // Same rationale as DAMAGED above.
                sku.setStatus(SkuStatus.LOST);
            } else {
                sku.setStatus(SkuStatus.AVAILABLE);
                restored++;
            }
        }
        // GOOD returns restore availableQuantity (each unit goes back to warehouse).
        // totalQuantity is never auto-changed — it reflects the fixed total ever registered.
        if (restored > 0) {
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() + restored);
        }
    }

    @Override
    public void markBorrowed(BorrowRequestDetail detail, Equipment equipment) {
        int newlyBorrowedFromAvailable = 0;
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            EquipmentSku sku = detailSku.getEquipmentSku();
            if (sku == null) continue;
            if (sku.getStatus() == SkuStatus.RESERVED) {
                sku.setStatus(SkuStatus.BORROWED);
            } else if (sku.getStatus() == SkuStatus.AVAILABLE) {
                // SKU is in warehouse but was not formally reserved (edge case — still safe to hand over).
                sku.setStatus(SkuStatus.BORROWED);
                newlyBorrowedFromAvailable++;
            } else {
                // Safety net: validateWarehouseHandover should have blocked this before we get here.
                // If we still reach this point it means the SKU is BORROWED by someone else,
                // DAMAGED, or LOST — physically not in the warehouse.
                throw new BadRequestException(
                        "Không thể bàn giao SKU \"" + sku.getSkuCode()
                                + "\" từ kho: thiết bị đang ở trạng thái " + sku.getStatus()
                                + " (không có trong kho). Vui lòng kiểm tra lại.");
            }
        }
        if (newlyBorrowedFromAvailable > 0) {
            equipment.setAvailableQuantity(
                    equipment.getAvailableQuantity() - newlyBorrowedFromAvailable);
        }
    }

    /**
     * Two-step SKU selection: native query finds IDs, then JPQL locks entities.
     */
    public List<EquipmentSku> findAndLockSkus(UUID equipmentId,
                                              OffsetDateTime borrowDate,
                                              OffsetDateTime returnDate,
                                              int quantity) {
        List<UUID> skuIds = skuRepository.findTopNSkuIdsWithNoOverlappingReservation(
                equipmentId, borrowDate, returnDate, PageRequest.of(0, quantity));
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
