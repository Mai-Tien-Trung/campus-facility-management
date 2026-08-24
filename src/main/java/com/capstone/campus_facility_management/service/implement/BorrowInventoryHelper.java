package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.returnEquipments.QuantityBreakdownRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.SkuConditionRequest;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown;
import com.capstone.campus_facility_management.entity.ConditionQuantitySnapshot;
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
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

    /**
     * Shared inventory and status-resolution helpers used by both
     * {@link BorrowUserServiceImpl} (user return flow) and
     * {@link BorrowAdminServiceImpl} (admin confirm/disapprove/confirm-return flows).
     *
     * <p>Reservation capacity and SKU assignment follow a <strong>time-slot</strong> model:
     * availability = {@code usableCapacity - sumOverlappingDemand(window)}.
     * Usable capacity excludes DAMAGED/LOST/MAINTENANCE/FOR_SALE/DISPOSED (BY_SERIAL via SKU status).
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
    private final BorrowRequestHistoryService borrowRequestHistoryService;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final EquipmentSkuLogService skuLogService;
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
     * Số đơn vị còn dùng được cho booking (không gồm DAMAGED/LOST/MAINTENANCE).
     *
     * <ul>
     *   <li>BY_SERIAL — đếm SKU usable (AVAILABLE + RESERVED + BORROWED).</li>
     *   <li>BY_QUANTITY — {@code availableQuantity + physicallyOutstanding}
     *       (đơn vị ngoài kho đang mượn), capped bởi {@code totalQuantity}.</li>
     * </ul>
     */
    public int usableCapacity(Equipment equipment) {
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            return (int) skuRepository.countUsableSkusByEquipmentId(equipment.getId());
        }
        int physicallyOut = borrowRequestDetailRepository
                .sumPhysicallyOutstandingQuantity(equipment.getId());
        int usable = equipment.getAvailableQuantity() + Math.max(0, physicallyOut);
        return Math.max(0, Math.min(equipment.getTotalQuantity(), usable));
    }

    /**
     * Số lượng còn khả dụng trong khung giờ [borrowDate, returnDate).
     * Công thức: {@code usableCapacity - sumOverlappingDemand(...)}.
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
        int capacity = usableCapacity(eq);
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
     * Gán reservation theo time-slot khi admin xác nhận một dòng thiết bị PENDING.
     * Luôn auto-pick serial (FIFO) theo {@code requestedQuantity} hiện tại
     * (đã giảm nếu admin trừ số lượng trước đó). Không trừ tồn kho vật lý.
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
        equipmentRepository.save(locked);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Optional pre-approve inventory deduction (normal requests only)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Trả về danh sách serial khả dụng trong khung giờ của đơn để admin chọn khi trừ kho.
     * Chỉ áp dụng cho thiết bị BY_SERIAL; trả về empty list cho BY_QUANTITY hoặc đơn không hợp lệ.
     *
     * @param detail dòng thiết bị cần tra
     */
    public List<com.capstone.campus_facility_management.dto.response.borrow.AvailableSkuResponse>
    getAvailableSkusForDeduct(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        if (equipment.getManagementType() != ManagementType.BY_SERIAL) {
            return List.of();
        }
        BorrowRequest request = detail.getBorrowRequest();
        OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(request.getExpectedBorrowDate());
        OffsetDateTime returnDate = BorrowTimeWindowUtil.truncateToMinute(request.getExpectedReturnDate());

        List<UUID> ids = skuRepository.findSkuIdsWithNoOverlappingReservation(
                equipment.getId(), borrowDate, returnDate);
        if (ids.isEmpty()) {
            return List.of();
        }
        // findByIdIn uses PESSIMISTIC_WRITE — cannot run inside the read-only list transaction.
        Map<UUID, EquipmentSku> byId = skuRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(EquipmentSku::getId, s -> s));
        return ids.stream()
                .map(byId::get)
                .filter(sku -> sku != null)
                .map(sku -> com.capstone.campus_facility_management.dto.response.borrow.AvailableSkuResponse
                        .builder()
                        .skuId(sku.getId())
                        .skuCode(sku.getSkuCode())
                        .build())
                .toList();
    }

    /**
     * Trừ số lượng trên dòng trước khi duyệt. Không trừ kho, không gán serial.
     *
     * @param detail     dòng thiết bị
     * @param deductQty  số lượng muốn trừ (7 − 4 → 4)
     * @param skuIds     serial loại khỏi FIFO — bắt buộc BY_SERIAL, size = deductQty
     * @return số lượng còn lại trên dòng
     */
    public int deductDetailInventory(BorrowRequestDetail detail, Integer deductQty, List<UUID> skuIds) {
        if (deductQty == null || deductQty < 1) {
            throw new BadRequestException("Số lượng trừ phải ít nhất 1.");
        }
        int original = detail.getRequestedQuantity();
        if (deductQty >= original) {
            throw new BadRequestException(
                    "Số lượng trừ (" + deductQty
                            + ") phải nhỏ hơn số lượng yêu cầu (" + original + ").");
        }
        int remainingQty = original - deductQty;

        String serialNote = "";
        if (detail.getEquipment().getManagementType() == ManagementType.BY_SERIAL) {
            if (skuIds == null || skuIds.size() != deductQty) {
                throw new BadRequestException(
                        "Vui lòng chọn đúng " + deductQty + " serial để trừ trên đơn.");
            }
            List<UUID> availableIds = skuRepository.findSkuIdsWithNoOverlappingReservation(
                    detail.getEquipment().getId(),
                    BorrowTimeWindowUtil.truncateToMinute(detail.getBorrowRequest().getExpectedBorrowDate()),
                    BorrowTimeWindowUtil.truncateToMinute(detail.getBorrowRequest().getExpectedReturnDate()));
            for (UUID id : skuIds) {
                if (!availableIds.contains(id)) {
                    throw new ConflictException(
                            "Serial " + id + " không khả dụng trong khung giờ yêu cầu.");
                }
            }
            detail.setExcludedSkuIds(new ArrayList<>(skuIds));
            List<String> codes = skuRepository.findAllById(skuIds).stream()
                    .map(EquipmentSku::getSkuCode)
                    .toList();
            if (!codes.isEmpty()) {
                serialNote = " Serial đã loại: " + String.join(", ", codes) + ".";
            }
        }

        applyLineQuantityReduction(detail, remainingQty, deductQty, serialNote);
        log.info("Borrow line deducted: detail={}, cut={}, remaining={}",
                detail.getId(), deductQty, remainingQty);
        return remainingQty;
    }

    private void applyLineQuantityReduction(BorrowRequestDetail detail, int remainingQty,
                                            int cut, String extraNote) {
        int original = remainingQty + cut;
        if (detail.getOriginalRequestedQuantity() == null) {
            detail.setOriginalRequestedQuantity(original);
        }
        detail.setRequestedQuantity(remainingQty);
        detail.setOutstandingQuantity(remainingQty);
        detail.setQuantityReductionNote(String.format(
                "Admin đã trừ bớt số lượng trên đơn: giảm %d thiết bị (từ %d xuống %d).%s",
                cut, original, remainingQty, extraNote == null ? "" : extraNote));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Warehouse handover — replace + auto-cut (shared with normal "Đã bàn giao" flow)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Kết quả fulfill kho cho một dòng thiết bị trong bàn giao.
     *
     * @param unmet    số đơn vị bị cắt giảm tự động (0 = đủ hàng hoặc thay thế đủ)
     * @param replaced số đơn vị thay thế từ kho (BY_SERIAL only; 0 với BY_QUANTITY)
     */
    public record HandoverFulfillResult(int unmet, int replaced) {}

    /**
     * Fulfills warehouse handover for a single confirmed, not-yet-handed-over line.
     *
     * <p>Mirrors Phase 2/3 logic from A→B accept ({@code AssetHandoverServiceImpl}):
     * <ol>
     *   <li>Count units physically in warehouse (BY_SERIAL: RESERVED/AVAILABLE assigned SKUs;
     *       BY_QUANTITY: {@code equipment.availableQuantity}).</li>
     *   <li>Attempt warehouse replacement for any shortage.</li>
     *   <li>Auto-cut {@code requestedQuantity} and {@code outstandingQuantity} if still short
     *       (including cut-to-zero when nothing can be fulfilled).</li>
     *   <li>Set {@code handoverConfirmedByAdmin = true}; write {@code quantityReductionNote}
     *       when a cut was applied. No note / unmet=0 when fully covered or replacement covers shortage.</li>
     * </ol>
     *
     * @return {@link HandoverFulfillResult} with {@code unmet} (units cut) and {@code replaced}
     *         (units sourced from warehouse replacement; BY_QUANTITY always 0)
     */
    public HandoverFulfillResult fulfillWarehouseHandoverDetail(BorrowRequest borrowRequest,
                                                                BorrowRequestDetail detail) {
        Equipment equipment = equipmentRepository.findByIdWithLock(detail.getEquipment().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + detail.getEquipment().getId()));
        int originalQty = detail.getRequestedQuantity();

        int held;
        int replaced;
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            SerialHandoverResult serialResult =
                    fulfillSerialWarehouseHandover(borrowRequest, detail, equipment, originalQty);
            held     = serialResult.held();
            replaced = serialResult.replaced();
        } else {
            held     = fulfillQuantityWarehouseHandover(detail, equipment, originalQty);
            replaced = 0; // BY_QUANTITY has no separate replacement concept
        }

        int unmet = Math.max(0, originalQty - held);

        detail.setOutstandingQuantity(Math.max(0, held));
        if (unmet > 0) {
            detail.setOriginalRequestedQuantity(originalQty);
            detail.setRequestedQuantity(held);
            detail.setQuantityReductionNote(buildReductionNote(unmet, originalQty, held));
            log.warn("[WAREHOUSE-HANDOVER] AUTOCUT: equipment='{}', originalQty={} → held={}, unmet={}",
                    equipment.getName(), originalQty, held, unmet);
        } else {
            log.info("[WAREHOUSE-HANDOVER] FULL: equipment='{}', held={}, replaced={}",
                    equipment.getName(), held, replaced);
        }
        detail.setHandoverConfirmedByAdmin(true);
        borrowRequestDetailRepository.save(detail);
        equipmentRepository.save(equipment);

        log.info("[WAREHOUSE-HANDOVER] detail={}, held={}, replaced={}, unmet={}, handoverConfirmed=true",
                detail.getId(), held, replaced, unmet);
        return new HandoverFulfillResult(unmet, replaced);
    }

    /** Kết quả nội bộ của fulfillSerialWarehouseHandover. */
    private record SerialHandoverResult(int held, int replaced) {}

    /**
     * BY_SERIAL: hands over in-warehouse SKUs (RESERVED/AVAILABLE), tries replacement for
     * any SKU that is no longer in-warehouse (BORROWED/DAMAGED/LOST/MAINTENANCE),
     * and removes unserviceable BorrowDetailSku rows from the detail.
     *
     * @return {@link SerialHandoverResult} with total held (handed+replaced) and replaced count
     */
    private SerialHandoverResult fulfillSerialWarehouseHandover(BorrowRequest borrowRequest,
                                               BorrowRequestDetail detail,
                                               Equipment equipment,
                                               int originalQty) {
        // Partition assigned SKUs: in-warehouse vs not deliverable from warehouse
        List<BorrowDetailSku> inWarehouse = detail.getAssignedSkus().stream()
                .filter(ds -> ds.getEquipmentSku() != null
                        && (ds.getEquipmentSku().getStatus() == SkuStatus.RESERVED
                        || ds.getEquipmentSku().getStatus() == SkuStatus.AVAILABLE))
                .collect(Collectors.toList());
        List<BorrowDetailSku> notInWarehouse = detail.getAssignedSkus().stream()
                .filter(ds -> ds.getEquipmentSku() == null
                        || (ds.getEquipmentSku().getStatus() != SkuStatus.RESERVED
                        && ds.getEquipmentSku().getStatus() != SkuStatus.AVAILABLE))
                .collect(Collectors.toList());

        int shortage = notInWarehouse.size();
        log.info("[WAREHOUSE-HANDOVER][SERIAL] equipment='{}', inWarehouse={}, shortage={}",
                equipment.getName(), inWarehouse.size(), shortage);

        // Remove undeliverable assignments (orphanRemoval will delete the rows)
        notInWarehouse.forEach(ds -> detail.getAssignedSkus().remove(ds));

        // Hand over in-warehouse SKUs (AVAILABLE or RESERVED → BORROWED)
        for (BorrowDetailSku ds : inWarehouse) {
            EquipmentSku sku = ds.getEquipmentSku();
            sku.setStatus(SkuStatus.BORROWED);
            skuRepository.save(sku);
        }
        int handed = inWarehouse.size();

        // Phase 2: replace shortage from warehouse
        int replaced = 0;
        if (shortage > 0) {
            OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(borrowRequest.getExpectedBorrowDate());
            OffsetDateTime returnDate  = BorrowTimeWindowUtil.truncateToMinute(borrowRequest.getExpectedReturnDate());

            Set<UUID> existingIds = detail.getAssignedSkus().stream()
                    .filter(ds -> ds.getEquipmentSku() != null)
                    .map(ds -> ds.getEquipmentSku().getId())
                    .collect(Collectors.toSet());

            List<EquipmentSku> candidates = findAndLockAvailableSkusForReplacement(
                    equipment.getId(), borrowDate, returnDate, shortage * 2);

            for (EquipmentSku sku : candidates) {
                if (replaced >= shortage) break;
                if (existingIds.contains(sku.getId())) continue;
                SkuStatus prev = sku.getStatus();
                if (prev != SkuStatus.AVAILABLE && prev != SkuStatus.RESERVED) continue;
                sku.setStatus(SkuStatus.BORROWED);
                skuRepository.save(sku);
                detail.getAssignedSkus().add(BorrowDetailSku.builder()
                        .borrowRequestDetail(detail)
                        .equipmentSku(sku)
                        .build());
                existingIds.add(sku.getId());
                replaced++;
                log.info("[WAREHOUSE-HANDOVER][SERIAL] replacement: sku={} ({} → BORROWED)",
                        sku.getSkuCode(), prev);
            }
            log.info("[WAREHOUSE-HANDOVER][SERIAL] shortage={}, replaced={}", shortage, replaced);
        }

        // Both AVAILABLE→BORROWED and RESERVED→BORROWED leave warehouse.
        // This method has no other availableQuantity decrement for these units.
        int leavingWarehouse = handed + replaced;
        if (leavingWarehouse > 0) {
            int prev = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(Math.max(0, prev - leavingWarehouse));
            log.info("[WAREHOUSE-HANDOVER][SERIAL] availableQty {} → {} (handed={}, replaced={})",
                    prev, equipment.getAvailableQuantity(), handed, replaced);
        }

        return new SerialHandoverResult(leavingWarehouse, replaced);
    }

    /**
     * BY_QUANTITY: deducts what is actually available; returns what was handed over.
     * If {@code availableQuantity < needed}, the difference becomes auto-cut unmet.
     */
    private int fulfillQuantityWarehouseHandover(BorrowRequestDetail detail,
                                                 Equipment equipment,
                                                 int originalQty) {
        int available = equipment.getAvailableQuantity();
        int held = Math.min(originalQty, Math.max(0, available));
        log.info("[WAREHOUSE-HANDOVER][QTY] equipment='{}', needed={}, available={}, held={}",
                equipment.getName(), originalQty, available, held);
        if (held > 0) {
            equipment.setAvailableQuantity(Math.max(0, available - held));
        }
        return held;
    }

    /**
     * Human-readable auto-cut note for warehouse / A→B shortage after replacement.
     * Used when {@code unmet > 0} (including cut-to-zero when {@code held == 0}).
     */
    public static String buildReductionNote(int unmet, int originalQty, int held) {
        return String.format(
            "Đã giảm số lượng: không đủ %d thiết bị trong kho. " +
            "Yêu cầu của bạn đã được tự động giảm từ %d xuống %d thiết bị.",
            unmet,
            originalQty,
            held );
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
        Equipment equipment = detail.getEquipment();
        strategyFor(equipment).releaseDetail(detail, equipment);
        equipmentRepository.save(equipment);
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
        Map<UUID, SkuStatus> prevStatuses = new HashMap<>();
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            for (BorrowDetailSku ds : detail.getAssignedSkus()) {
                EquipmentSku sku = ds.getEquipmentSku();
                if (sku != null) {
                    prevStatuses.put(sku.getId(), sku.getStatus());
                }
            }
        }

        strategyFor(equipment).markBorrowed(detail, equipment);
        equipmentRepository.save(equipment);
        detail.setHandoverConfirmedByAdmin(true);

        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            BorrowRequest request = detail.getBorrowRequest();
            for (BorrowDetailSku ds : detail.getAssignedSkus()) {
                EquipmentSku sku = ds.getEquipmentSku();
                if (sku == null) {
                    continue;
                }
                SkuStatus from = prevStatuses.getOrDefault(sku.getId(), SkuStatus.RESERVED);
                SkuStatus to = sku.getStatus();
                if (from != to) {
                    skuLogService.logStatusChange(
                            sku,
                            from,
                            to,
                            null,
                            SkuLogSource.BORROW_APPROVE,
                            "Bàn giao thiết bị — đơn mượn " + request.getId());
                }
            }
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

        BorrowStatus previous = borrowRequest.getStatus();
        borrowRequest.setStatus(BorrowStatus.BORROWED);
        borrowRequestRepository.save(borrowRequest);
        log.info("All lines handed over — borrow request BORROWED: id={}", borrowRequest.getId());
        if (previous != BorrowStatus.BORROWED) {
            borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.HANDOVER_COLLECTED,
                    previous, BorrowStatus.BORROWED, null, "Đã bàn giao đủ thiết bị — đơn chuyển BORROWED.");
        }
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
            borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.REJECTED,
                    previous, BorrowStatus.REJECTED, null, "Admin từ chối toàn bộ dòng thiết bị.");
            borrowNotificationService.onRequestResolved(borrowRequest, previous);
        } else if (anyConfirmed) {
            borrowRequest.setStatus(BorrowStatus.APPROVED);
            details.stream()
                    .filter(BorrowRequestDetail::isDisapprovedByAdmin)
                    .forEach(this::releaseDetailInventory);
            borrowRequestRepository.save(borrowRequest);
            log.info("Request APPROVED (some items may be disapproved): id={}", borrowRequest.getId());
            if (previous != BorrowStatus.APPROVED) {
                borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.APPROVED,
                        previous, BorrowStatus.APPROVED, null, "Admin duyệt đơn mượn.");
            }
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
            if (detailSku.getLecturerReturnCondition() == null) {
                detailSku.setLecturerReturnCondition(conditionMap.get(skuId));
            }
            detailSku.setReturnSubmittedAt(submittedAt);
        }
    }

    /**
     * Cộng dồn phân bổ tình trạng người mượn báo cáo (không bị admin ghi đè).
     */
    public void mergeLecturerQuantitySnapshot(BorrowRequestDetail detail,
                                              List<QuantityBreakdownRequest> batch) {
        if (batch == null || batch.isEmpty()) {
            return;
        }
        Map<ItemCondition, Integer> merged = new EnumMap<>(ItemCondition.class);
        if (detail.getLecturerQuantityBreakdown() != null) {
            for (ConditionQuantitySnapshot row : detail.getLecturerQuantityBreakdown()) {
                if (row.getCondition() != null && row.getQuantity() > 0) {
                    merged.merge(row.getCondition(), row.getQuantity(), Integer::sum);
                }
            }
        }
        for (QuantityBreakdownRequest b : batch) {
            if (b.getCondition() != null && b.getQuantity() > 0) {
                merged.merge(b.getCondition(), b.getQuantity(), Integer::sum);
            }
        }
        List<ConditionQuantitySnapshot> snapshot = new ArrayList<>();
        merged.forEach((condition, quantity) -> snapshot.add(
                ConditionQuantitySnapshot.builder().condition(condition).quantity(quantity).build()));
        detail.setLecturerQuantityBreakdown(snapshot);
    }

    /**
     * Nếu chưa có snapshot (đơn cũ / confirm không qua submit), chụp batch pending hiện tại.
     */
    public void snapshotPendingLecturerBreakdownIfMissing(BorrowRequestDetail detail) {
        if (detail.getLecturerQuantityBreakdown() != null
                && !detail.getLecturerQuantityBreakdown().isEmpty()) {
            return;
        }
        List<QuantityBreakdownRequest> pending = detail.getQuantityBreakdown().stream()
                .filter(BorrowReturnQuantityBreakdown::isPending)
                .map(b -> QuantityBreakdownRequest.builder()
                        .condition(b.getCondition())
                        .quantity(b.getQuantity())
                        .build())
                .toList();
        mergeLecturerQuantitySnapshot(detail, pending);
    }

    /** Chụp tình trạng người mượn trên SKU pending trước khi admin ghi đè. */
    public void snapshotLecturerSkuConditionsIfMissing(List<BorrowDetailSku> pendingSkus) {
        for (BorrowDetailSku sku : pendingSkus) {
            if (sku.getLecturerReturnCondition() == null && sku.getReturnCondition() != null) {
                sku.setLecturerReturnCondition(sku.getReturnCondition());
            }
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
        BorrowStatus previous = borrowRequest.getStatus();

        if (anyAwaitingAdmin) {
            borrowRequest.setStatus(BorrowStatus.RETURNING);
            return false;
        }
        if (anyStillOut) {
            OffsetDateTime now = OffsetDateTime.now();
            BorrowStatus next;
            if (borrowRequest.getExpectedReturnDate() != null
                    && !borrowRequest.getExpectedReturnDate().isAfter(now)) {
                next = BorrowStatus.OVERDUE;
                borrowRequest.setStatus(next);
                if (borrowRequest.getOverdueAt() == null) {
                    borrowRequest.setOverdueAt(now);
                }
            } else {
                next = BorrowStatus.BORROWED;
                borrowRequest.setStatus(next);
            }
            if (previous != next) {
                borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.RETURN_PARTIAL,
                        previous, next, null, "Admin xác nhận trả một phần — còn thiết bị outstanding.");
            }
            return false;
        }

        borrowRequest.setStatus(BorrowStatus.RETURNED);
        borrowRequest.setActualReturnDate(OffsetDateTime.now());
        log.info("All items fully returned — borrow request RETURNED: id={}", borrowRequest.getId());
        borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.RETURNED,
                previous, BorrowStatus.RETURNED, null, "Admin xác nhận trả đủ — đơn hoàn tất.");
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
