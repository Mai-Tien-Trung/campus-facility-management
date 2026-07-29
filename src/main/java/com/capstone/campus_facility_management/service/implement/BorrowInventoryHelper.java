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
        return Math.max(0, eq.getTotalQuantity() - overlapping);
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
        strategyFor(detail.getEquipment()).releaseOnReturn(detail, detail.getEquipment());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Mark SKUs borrowed
    // ─────────────────────────────────────────────────────────────────────────

    public void markSkusBorrowed(BorrowRequest borrowRequest) {
        for (BorrowRequestDetail detail : borrowRequest.getDetails()) {
            if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) continue;
            if (detail.isHandoverConfirmedByAdmin()) continue; // already handed over (e.g. A→B)
            Equipment equipment = detail.getEquipment();
            strategyFor(equipment).markBorrowed(detail, equipment);
            detail.setHandoverConfirmedByAdmin(true);
        }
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
     * Ghi đè toàn bộ quantityBreakdown của một dòng BY_QUANTITY.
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
                            .build());
        }
    }
}
