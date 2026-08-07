package com.capstone.campus_facility_management.service.implement.inventory;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown;
import com.capstone.campus_facility_management.entity.Equipment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
@Slf4j
public class QuantityInventoryStrategy implements InventoryReservationStrategy {

    @Override
    public ManagementType supports() {
        return ManagementType.BY_QUANTITY;
    }

    @Override
    public void reserveOnConfirm(BorrowRequestDetail detail, Equipment equipment,
                                 OffsetDateTime borrowDate, OffsetDateTime returnDate, int qty) {
        // BY_QUANTITY uses time-slot validation only; no physical availableQuantity mutation.
        log.info("BY_QUANTITY confirmed (time-slot): equipment={}, qty={}",
                equipment.getId(), qty);
    }

    @Override
    public void releaseDetail(BorrowRequestDetail detail, Equipment equipment) {
        // BY_QUANTITY: slot reservation only — no availableQuantity restore needed.
    }

    @Override
    public void releaseOnReturn(BorrowRequestDetail detail, Equipment equipment) {
        int goodQty = detail.getQuantityBreakdown().stream()
                .filter(b -> b.isPending() && b.getCondition() == ItemCondition.GOOD)
                .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                .sum();
        int damagedQty = detail.getQuantityBreakdown().stream()
                .filter(b -> b.isPending() && b.getCondition() == ItemCondition.DAMAGED)
                .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                .sum();
        int lostQty = detail.getQuantityBreakdown().stream()
                .filter(b -> b.isPending() && b.getCondition() == ItemCondition.LOST)
                .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                .sum();
        // Fallback: if no pending rows (legacy full return), count all
        if (goodQty + damagedQty + lostQty == 0) {
            goodQty = detail.getQuantityBreakdown().stream()
                    .filter(b -> b.getCondition() == ItemCondition.GOOD)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
            damagedQty = detail.getQuantityBreakdown().stream()
                    .filter(b -> b.getCondition() == ItemCondition.DAMAGED)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
            lostQty = detail.getQuantityBreakdown().stream()
                    .filter(b -> b.getCondition() == ItemCondition.LOST)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
        }
        log.info("BY_QUANTITY confirm-return: equipment={}, good={}, damaged={}, lost={}",
                equipment.getId(), goodQty, damagedQty, lostQty);

        // DAMAGED and LOST units leave the usable pool permanently.
        // totalQuantity is fixed (admin-set) and never auto-changed by code.
        // Only availableQuantity decreases, so future booking-slot calculations
        // (remaining = availableQuantity − overlappingDemand) correctly reflect capacity.
        int unserviceable = damagedQty + lostQty;
        if (unserviceable > 0) {
            int prevAvailable = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(Math.max(0, prevAvailable - unserviceable));
            log.warn("BY_QUANTITY confirm-return: equipment={}, damaged={}, lost={} — "
                    + "availableQty {} → {} (totalQty={} unchanged)",
                    equipment.getId(), damagedQty, lostQty,
                    prevAvailable, equipment.getAvailableQuantity(),
                    equipment.getTotalQuantity());
        }
    }

    @Override
    public void markBorrowed(BorrowRequestDetail detail, Equipment equipment) {
        // BY_QUANTITY: no SKU status changes needed.
    }
}
