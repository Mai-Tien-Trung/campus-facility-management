package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.returnEquipments.QuantityBreakdownRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.SkuConditionRequest;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowDetailSkuRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.implement.inventory.InventoryReservationStrategy;
import com.capstone.campus_facility_management.service.implement.inventory.SerialInventoryStrategy;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Shared inventory and status-resolution helpers used by both
 * {@link BorrowUserServiceImpl} (user return flow) and
 * {@link BorrowAdminServiceImpl} (admin confirm/disapprove/confirm-return flows).
 *
 * <p>Reservation capacity and SKU assignment follow a <strong>time-slot</strong> model:
 * availability = {@code totalQuantity - sumOverlappingDemand(window)}.
 * Demand includes OVERDUE/RETURNING (held until returned; effective end extends to now).
 *
 * <p>Type-specific inventory operations (reserve, release, return, mark-borrowed) are
 * delegated to {@link InventoryReservationStrategy} implementations via the Strategy pattern.</p>
 *
 * All methods rely on the caller's existing {@code @Transactional} context.
 * JPA dirty-checking handles entity persistence; only explicit saves
 * (e.g., in {@link #resolveRequestStatus}) go through the repository.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowInventoryHelper {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final BorrowDetailSkuRepository borrowDetailSkuRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final List<InventoryReservationStrategy> strategies;

    @PersistenceContext
    private EntityManager entityManager;

    private Map<ManagementType, InventoryReservationStrategy> strategyMap;

    @PostConstruct
    void initStrategyMap() {
        strategyMap = strategies.stream()
                .collect(Collectors.toMap(InventoryReservationStrategy::supports, Function.identity()));
    }

    private InventoryReservationStrategy strategyFor(Equipment equipment) {
        InventoryReservationStrategy strategy = strategyMap.get(equipment.getManagementType());
        if (strategy == null) {
            throw new IllegalStateException(
                    "No inventory strategy for management type: " + equipment.getManagementType());
        }
        return strategy;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Time-slot availability
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Số lượng còn khả dụng trong khung giờ [borrowDate, returnDate).
     * Công thức: {@code totalQuantity - sumOverlappingDemand(...)}.
     */
    public int remainingInWindow(UUID equipmentId, OffsetDateTime borrowDate,
                                 OffsetDateTime returnDate, UUID excludeRequestId) {
        int overlapping = borrowRequestDetailRepository.sumOverlappingDemand(
                equipmentId,
                BorrowTimeWindowUtil.truncateToMinute(borrowDate),
                BorrowTimeWindowUtil.truncateToMinute(returnDate),
                excludeRequestId);
        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + equipmentId));
        // BY_QUANTITY: capacity = availableQuantity (permanently reduced for DAMAGED/LOST units).
        // BY_SERIAL:   capacity = totalQuantity (manageable via SKU statuses; overlapping demand
        //              already excludes DAMAGED/LOST serials through the SKU-status filter).
        int capacity = (eq.getManagementType() == ManagementType.BY_SERIAL)
                ? eq.getTotalQuantity()
                : eq.getAvailableQuantity();
        return Math.max(0, capacity - overlapping);
    }

    /**
     * Free BY_QUANTITY units available to replace DAMAGED/LOST shortage on A→B handover.
     *
     * <p>A's outstanding demand must not block the check — A is finishing via this handover.
     * GOOD units already transferred from A are subtracted so they are not double-counted as
     * both "transferred" and "spare warehouse stock".
     *
     * @param fromDetailBeingReleased A's detail (outstanding zeroed + flushed before the query)
     * @param excludeRecipientRequestId B's borrow request id
     * @param goodAlreadyHeld           GOOD units already counted for B from Phase 1
     * @return spare units that can cover shortage (never negative)
     */
    public int freeQuantityForHandoverReplacement(
            UUID equipmentId,
            OffsetDateTime borrowDate,
            OffsetDateTime returnDate,
            UUID excludeRecipientRequestId,
            BorrowRequestDetail fromDetailBeingReleased,
            int goodAlreadyHeld) {
        // Release A's hold so sumOverlappingDemand no longer counts the overdue line.
        fromDetailBeingReleased.setOutstandingQuantity(0);
        entityManager.flush();

        int windowRemaining = remainingInWindow(
                equipmentId, borrowDate, returnDate, excludeRecipientRequestId);
        int free = Math.max(0, windowRemaining - Math.max(0, goodAlreadyHeld));
        log.info("[HANDOVER-REPLACE] BY_QUANTITY freeStock: windowRemaining={}, goodHeld={}, free={}",
                windowRemaining, goodAlreadyHeld, free);
        return free;
    }

    /**
     * Chọn N SKU không có reservation chồng khung giờ, rồi pessimistic lock qua JPQL.
     * Delegates to {@link SerialInventoryStrategy#findAndLockSkus}.
     */
    public List<EquipmentSku> findAndLockSkusWithNoOverlappingReservation(
            UUID equipmentId,
            OffsetDateTime borrowDate,
            OffsetDateTime returnDate,
            int quantity) {
        SerialInventoryStrategy serial = (SerialInventoryStrategy) strategyMap.get(ManagementType.BY_SERIAL);
        return serial.findAndLockSkus(equipmentId, borrowDate, returnDate, quantity);
    }

    /**
     * Replacement-specific variant: only returns SKUs with status {@code AVAILABLE} or
     * {@code RESERVED} that have no overlapping confirmed reservation in the given window.
     * BORROWED serials are excluded so they never consume the shortage quota.
     *
     * <p>Fetches {@code quantity} IDs via the dedicated native query, then pessimistic-locks
     * the entities via JPQL — same two-step pattern as {@link #findAndLockSkusWithNoOverlappingReservation}.
     *
     * @param quantity maximum number of SKUs to return
     */
    public List<EquipmentSku> findAndLockAvailableSkusForReplacement(
            UUID equipmentId,
            OffsetDateTime borrowDate,
            OffsetDateTime returnDate,
            int quantity) {
        List<UUID> skuIds = skuRepository.findTopNAvailableSkuIdsForReplacement(
                equipmentId, borrowDate, returnDate, PageRequest.of(0, quantity));
        if (skuIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, EquipmentSku> byId = skuRepository.findByIdIn(skuIds).stream()
                .collect(Collectors.toMap(EquipmentSku::getId, s -> s));
        List<EquipmentSku> ordered = new java.util.ArrayList<>(skuIds.size());
        for (UUID id : skuIds) {
            EquipmentSku sku = byId.get(id);
            if (sku != null) ordered.add(sku);
        }
        log.debug("[HANDOVER-REPLACE] findAvailableSkusForReplacement: equipment={}, requested={}, found={}",
                equipmentId, quantity, ordered.size());
        return ordered;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Inventory reservation — gọi khi admin confirm một dòng thiết bị
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Đồng bộ {@code availableQuantity} với tổng dòng đã confirm còn hiệu lực.
     */
    public void reconcileAvailableQuantity(Equipment equipment) {
        if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
            return;
        }
        int activeLocked = borrowRequestDetailRepository.sumActiveConfirmedQuantity(equipment.getId());
        int expectedAvailable = Math.max(0, equipment.getTotalQuantity() - activeLocked);
        if (equipment.getAvailableQuantity() != expectedAvailable) {
            log.warn("Reconciling BY_QUANTITY available: equipment={}, {} -> {} (activeLocked={})",
                    equipment.getId(), equipment.getAvailableQuantity(), expectedAvailable, activeLocked);
            equipment.setAvailableQuantity(expectedAvailable);
            equipmentRepository.save(equipment);
        }
    }

    /**
     * Gán reservation theo time-slot khi admin xác nhận một dòng thiết bị PENDING.
     * Delegates type-specific logic to the appropriate {@link InventoryReservationStrategy}.
     *
     * @throws ConflictException nếu không đủ slot trong khung giờ
     */
    public void reserveDetailInventoryOnConfirm(BorrowRequestDetail detail) {
        BorrowRequest request = detail.getBorrowRequest();
        OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(request.getExpectedBorrowDate());
        OffsetDateTime returnDate = BorrowTimeWindowUtil.truncateToMinute(request.getExpectedReturnDate());
        int qty = detail.getRequestedQuantity();

        Equipment locked = equipmentRepository.findByIdWithLock(detail.getEquipment().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + detail.getEquipment().getId()));

        int remaining = remainingInWindow(locked.getId(), borrowDate, returnDate, request.getId());
        if (qty > remaining) {
            throw new ConflictException(
                    "Trong khung thời gian này chỉ còn " + remaining + " "
                            + locked.getName() + " khả dụng"
                            + " (cần: " + qty + "). Vui lòng từ chối dòng này.");
        }

        strategyFor(locked).reserveOnConfirm(detail, locked, borrowDate, returnDate, qty);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Inventory release
    // ─────────────────────────────────────────────────────────────────────────

    public void releaseInventory(BorrowRequest borrowRequest) {
        for (BorrowRequestDetail detail : borrowRequest.getDetails()) {
            releaseDetailInventory(detail);
        }
    }

    public void releaseConfirmedLinesInventory(BorrowRequest borrowRequest) {
        borrowRequest.getDetails().stream()
                .filter(BorrowRequestDetail::isConfirmedByAdmin)
                .forEach(this::releaseDetailInventory);
    }

    public void releaseDetailInventory(BorrowRequestDetail detail) {
        strategyFor(detail.getEquipment()).releaseDetail(detail, detail.getEquipment());
    }

    public void releaseReturnedDetailInventory(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        strategyFor(equipment).releaseOnReturn(detail, equipment);
        // Explicit save ensures totalQuantity / availableQuantity changes (e.g. DAMAGED/LOST
        // reductions in both SerialInventoryStrategy and QuantityInventoryStrategy) are
        // persisted even if the Equipment entity falls outside the caller's dirty-check scope.
        equipmentRepository.save(equipment);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Mark SKUs borrowed
    // ─────────────────────────────────────────────────────────────────────────

    public void markSkusBorrowed(BorrowRequest borrowRequest) {
        for (BorrowRequestDetail detail : borrowRequest.getDetails()) {
            if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) continue;
            if (detail.isHandoverConfirmedByAdmin()) continue; // already handed over (e.g. A→B)
            markDetailBorrowed(detail);
        }
    }

    public void markDetailBorrowed(BorrowRequestDetail detail) {
        if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
            return;
        }
        if (detail.isHandoverConfirmedByAdmin()) {
            return;
        }
        Equipment equipment = detail.getEquipment();
        strategyFor(equipment).markBorrowed(detail, equipment);
        detail.setHandoverConfirmedByAdmin(true);
    }

    /**
     * Promote APPROVED → BORROWED when every confirmed line has been handed over
     * (warehouse and/or A→B). No-op if any confirmed line is still pending handover.
     *
     * @return true if status became BORROWED
     */
    public boolean promoteToBorrowedIfFullyHandedOver(BorrowRequest borrowRequest) {
        boolean allHandedOver = borrowRequest.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .allMatch(BorrowRequestDetail::isHandoverConfirmedByAdmin);

        if (!allHandedOver) {
            return false;
        }

        borrowRequest.setStatus(BorrowStatus.BORROWED);
        borrowRequestRepository.save(borrowRequest);
        log.info("All lines handed over — borrow request BORROWED: id={}", borrowRequest.getId());
        return true;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Status resolution
    // ─────────────────────────────────────────────────────────────────────────

    public void resolveRequestStatus(BorrowRequest borrowRequest) {
        List<BorrowRequestDetail> details = borrowRequest.getDetails();

        boolean allDecided = details.stream()
                .allMatch(d -> d.isConfirmedByAdmin() || d.isDisapprovedByAdmin());

        if (!allDecided) {
            return;
        }

        BorrowStatus previous = borrowRequest.getStatus();
        boolean anyConfirmed = details.stream().anyMatch(BorrowRequestDetail::isConfirmedByAdmin);
        boolean allDisapproved = details.stream().allMatch(BorrowRequestDetail::isDisapprovedByAdmin);

        if (allDisapproved) {
            borrowRequest.setStatus(BorrowStatus.REJECTED);
            releaseInventory(borrowRequest);
            borrowRequestRepository.save(borrowRequest);
            log.info("All items disapproved — borrow request REJECTED: id={}", borrowRequest.getId());
            borrowNotificationService.onRequestResolved(borrowRequest, previous);
        } else if (anyConfirmed) {
            borrowRequest.setStatus(BorrowStatus.APPROVED);
            details.stream()
                    .filter(BorrowRequestDetail::isDisapprovedByAdmin)
                    .forEach(this::releaseDetailInventory);
            borrowRequestRepository.save(borrowRequest);
            log.info("Request APPROVED (some items may be disapproved): id={}", borrowRequest.getId());
            borrowNotificationService.onRequestResolved(borrowRequest, previous);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SKU condition mapping
    // ─────────────────────────────────────────────────────────────────────────

    public Map<UUID, ItemCondition> toSkuConditionMap(List<SkuConditionRequest> skuConditions) {
        return skuConditions.stream()
                .collect(Collectors.toMap(SkuConditionRequest::getSkuId, SkuConditionRequest::getCondition));
    }

    public void applySkuConditionsToDetail(BorrowRequestDetail detail, Map<UUID, ItemCondition> conditionMap) {
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            UUID skuId = detailSku.getEquipmentSku() != null
                    ? detailSku.getEquipmentSku().getId() : null;
            if (skuId != null && conditionMap.containsKey(skuId)) {
                detailSku.setReturnCondition(conditionMap.get(skuId));
            }
        }
    }

    /**
     * Apply early-return SKU conditions: set condition + mark as submitted for admin confirm.
     */
    public void submitSkuReturnConditions(BorrowRequestDetail detail,
                                          Map<UUID, ItemCondition> conditionMap,
                                          OffsetDateTime submittedAt) {
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            UUID skuId = detailSku.getEquipmentSku() != null
                    ? detailSku.getEquipmentSku().getId() : null;
            if (skuId == null || !conditionMap.containsKey(skuId)) {
                continue;
            }
            if (detailSku.isReturnConfirmedByAdmin()) {
                throw new BadRequestException(
                        "SKU đã được xác nhận trả trước đó: " + detailSku.getEquipmentSku().getSkuCode());
            }
            if (detailSku.getReturnSubmittedAt() != null) {
                throw new BadRequestException(
                        "SKU đang chờ admin xác nhận trả: " + detailSku.getEquipmentSku().getSkuCode());
            }
            detailSku.setReturnCondition(conditionMap.get(skuId));
            detailSku.setReturnSubmittedAt(submittedAt);
        }
    }

    /**
     * Replace only pending quantity-breakdown rows (current early-return batch).
     * Confirmed history rows are kept.
     */
    public void replacePendingQuantityBreakdown(BorrowRequestDetail detail,
                                                List<QuantityBreakdownRequest> breakdown) {
        detail.getQuantityBreakdown().removeIf(BorrowReturnQuantityBreakdown::isPending);
        entityManager.flush();
        for (QuantityBreakdownRequest b : breakdown) {
            detail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(detail)
                            .condition(b.getCondition())
                            .quantity(b.getQuantity())
                            .pending(true)
                            .build());
        }
    }

    /**
     * Ghi đè toàn bộ quantityBreakdown của một dòng BY_QUANTITY.
     * @deprecated Prefer {@link #replacePendingQuantityBreakdown} for early return.
     */
    public void replaceQuantityBreakdown(BorrowRequestDetail detail,
                                         List<QuantityBreakdownRequest> breakdown) {
        detail.getQuantityBreakdown().clear();
        entityManager.flush();
        for (QuantityBreakdownRequest b : breakdown) {
            detail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(detail)
                            .condition(b.getCondition())
                            .quantity(b.getQuantity())
                            .pending(true)
                            .build());
        }
    }

    /**
     * After admin confirms a return batch on one line, resolve header status:
     * RETURNING (more pending) / BORROWED or OVERDUE (still holding) / RETURNED (done).
     *
     * @return true if status became RETURNED
     */
    public boolean resolveStatusAfterReturnConfirm(BorrowRequest borrowRequest) {
        List<BorrowRequestDetail> active = borrowRequest.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .toList();

        for (BorrowRequestDetail d : active) {
            d.ensureOutstandingInitialized();
        }

        boolean anyAwaitingAdmin = active.stream().anyMatch(this::hasPendingReturnBatch);
        boolean anyStillOut = active.stream().anyMatch(d -> d.effectiveOutstandingQuantity() > 0);

        if (anyAwaitingAdmin) {
            borrowRequest.setStatus(BorrowStatus.RETURNING);
            return false;
        }
        if (anyStillOut) {
            OffsetDateTime now = OffsetDateTime.now();
            if (borrowRequest.getExpectedReturnDate() != null
                    && !borrowRequest.getExpectedReturnDate().isAfter(now)) {
                borrowRequest.setStatus(BorrowStatus.OVERDUE);
                if (borrowRequest.getOverdueAt() == null) {
                    borrowRequest.setOverdueAt(now);
                }
            } else {
                borrowRequest.setStatus(BorrowStatus.BORROWED);
            }
            return false;
        }

        borrowRequest.setStatus(BorrowStatus.RETURNED);
        borrowRequest.setActualReturnDate(OffsetDateTime.now());
        log.info("All items fully returned — borrow request RETURNED: id={}", borrowRequest.getId());
        return true;
    }

    public boolean hasPendingReturnBatch(BorrowRequestDetail detail) {
        if (detail.getReturnSubmittedAt() != null) {
            return true;
        }
        if (detail.getQuantityBreakdown() != null
                && detail.getQuantityBreakdown().stream().anyMatch(BorrowReturnQuantityBreakdown::isPending)) {
            return true;
        }
        return detail.getAssignedSkus().stream()
                .anyMatch(s -> s.getReturnSubmittedAt() != null && !s.isReturnConfirmedByAdmin());
    }

    public int pendingReturnQuantity(BorrowRequestDetail detail) {
        int pending = detail.getQuantityBreakdown().stream()
                .filter(BorrowReturnQuantityBreakdown::isPending)
                .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                .sum();
        if (pending > 0) {
            return pending;
        }
        // Heal: return submitted but is_pending flags missing — treat all current rows as the batch
        if (detail.getReturnSubmittedAt() != null && !detail.getQuantityBreakdown().isEmpty()) {
            detail.getQuantityBreakdown().forEach(b -> b.setPending(true));
            return detail.getQuantityBreakdown().stream()
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
        }
        return 0;
    }
}
