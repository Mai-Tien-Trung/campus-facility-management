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
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.service.implement.inventory.InventoryReservationStrategy;
import com.capstone.campus_facility_management.service.implement.inventory.SerialInventoryStrategy;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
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
     * availability = {@code usableCapacity - sumOverlappingDemand(window)}.
     * Usable capacity excludes DAMAGED/LOST/MAINTENANCE/FOR_SALE/DISPOSED (BY_SERIAL via SKU status).
     * Demand includes DRAFT|PENDING|APPROVED|BORROWED|OVERDUE|RETURNING until expectedReturn + buffer.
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
    private final BorrowTimingProperties borrowTiming;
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
                excludeRequestId,
                borrowTiming.turnoverBufferMinutes());
        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + equipmentId));
        int capacity = usableCapacity(eq);
        return Math.max(0, capacity - overlapping);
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
                equipment.getId(), borrowDate, returnDate, borrowTiming.turnoverBufferMinutes());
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
                    BorrowTimeWindowUtil.truncateToMinute(detail.getBorrowRequest().getExpectedReturnDate()),
                    borrowTiming.turnoverBufferMinutes());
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
    // Warehouse handover — hand assigned in-warehouse units, then auto-cut
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Kết quả fulfill kho cho một dòng thiết bị trong bàn giao.
     *
     * @param unmet số đơn vị bị cắt giảm tự động (0 = đủ hàng đã gán trong kho)
     */
    public record HandoverFulfillResult(int unmet, boolean disapprovedDueToZero) {

        public HandoverFulfillResult(int unmet) {
            this(unmet, false);
        }
    }

    /**
     * Fulfills warehouse handover for a single confirmed, not-yet-handed-over line.
     *
     * <ol>
     *   <li>Keep units B already holds from A→B; hand only the remaining shortage from warehouse.</li>
     *   <li>BY_SERIAL: assigned RESERVED/AVAILABLE, then extra AVAILABLE for remaining need.
     *       BY_QUANTITY: {@code equipment.availableQuantity} for remaining need only.</li>
     *   <li>Auto-cut if warehouse still cannot fill. Never replaces DAMAGED/LOST/BORROWED SKUs.</li>
     *   <li>When nothing can be handed ({@code held == 0}), auto-disapprove the line instead of
     *       confirming with quantity 0.</li>
     *   <li>Otherwise set {@code handoverConfirmedByAdmin = true}; write
     *       {@code quantityReductionNote} when a partial cut was applied.</li>
     * </ol>
     */
    public HandoverFulfillResult fulfillWarehouseHandoverDetail(BorrowRequest borrowRequest,
                                                                BorrowRequestDetail detail) {
        Equipment equipment = equipmentRepository.findByIdWithLock(detail.getEquipment().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + detail.getEquipment().getId()));
        int originalQty = detail.getRequestedQuantity();
        int alreadyHeld = physicallyHeldFromAssetHandover(detail, originalQty);

        int fromWarehouse;
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            fromWarehouse = fulfillSerialWarehouseHandover(detail, equipment, originalQty, alreadyHeld);
        } else {
            fromWarehouse = fulfillQuantityWarehouseHandover(detail, equipment, originalQty, alreadyHeld);
        }

        int held = alreadyHeld + fromWarehouse;
        int unmet = Math.max(0, originalQty - held);

        if (held == 0 && unmet > 0) {
            disapproveLineDueToZeroFulfillment(detail, originalQty,
                    buildDisapproveNoteForZeroFulfillment(originalQty,
                            "Kho không đủ hàng tại thời điểm bàn giao."));
            borrowRequestDetailRepository.save(detail);
            equipmentRepository.save(equipment);
            log.warn("[WAREHOUSE-HANDOVER] AUTO-DISAPPROVE: equipment='{}', originalQty={}, unmet={}",
                    equipment.getName(), originalQty, unmet);
            return new HandoverFulfillResult(unmet, true);
        }

        detail.setOutstandingQuantity(Math.max(0, held));
        if (unmet > 0) {
            detail.setOriginalRequestedQuantity(originalQty);
            detail.setRequestedQuantity(held);
            detail.setQuantityReductionNote(buildReductionNote(unmet, originalQty, held));
            log.warn("[WAREHOUSE-HANDOVER] AUTOCUT: equipment='{}', originalQty={} → held={}, unmet={}",
                    equipment.getName(), originalQty, held, unmet);
        } else {
            log.info("[WAREHOUSE-HANDOVER] FULL: equipment='{}', held={}",
                    equipment.getName(), held);
        }
        detail.setHandoverConfirmedByAdmin(true);
        borrowRequestDetailRepository.save(detail);
        equipmentRepository.save(equipment);

        log.info("[WAREHOUSE-HANDOVER] detail={}, alreadyHeld={}, fromWarehouse={}, held={}, unmet={}, handoverConfirmed=true",
                detail.getId(), alreadyHeld, fromWarehouse, held, unmet);
        return new HandoverFulfillResult(unmet);
    }

    /**
     * Auto-disapprove a confirmed line when auto-cut would reduce fulfillable quantity to zero.
     */
    public void disapproveLineDueToZeroFulfillment(BorrowRequestDetail detail, int originalQty, String note) {
        releaseDetailInventory(detail);
        if (detail.getOriginalRequestedQuantity() == null) {
            detail.setOriginalRequestedQuantity(originalQty);
        }
        detail.setOutstandingQuantity(0);
        detail.setConfirmedByAdmin(false);
        detail.setDisapprovedByAdmin(true);
        detail.setHandoverConfirmedByAdmin(false);
        detail.setQuantityReductionNote(null);
        detail.setDisapproveNote(note);
    }

    /**
     * Units B already physically holds after an accepted A→B transfer.
     * Pre-handover {@code outstanding == requested} is a commitment, not physical stock.
     */
    int physicallyHeldFromAssetHandover(BorrowRequestDetail detail, int requested) {
        if (detail.getEquipment().getManagementType() == ManagementType.BY_SERIAL) {
            return countPhysicallyHeldSkus(detail);
        }
        int outstanding = detail.getOutstandingQuantity();
        if (!detail.isHandoverConfirmedByAdmin() && outstanding > 0 && outstanding < requested) {
            return outstanding;
        }
        return 0;
    }

    /**
     * BORROWED SKUs on {@code detail} that are not still held by another active request.
     * Time-slot dual-assignments are excluded; A→B transfers are counted.
     */
    public int countPhysicallyHeldSkus(BorrowRequestDetail detail) {
        if (detail.getAssignedSkus() == null || detail.getAssignedSkus().isEmpty()) {
            return 0;
        }
        int count = 0;
        for (BorrowDetailSku ds : detail.getAssignedSkus()) {
            EquipmentSku sku = ds.getEquipmentSku();
            if (sku == null || sku.getStatus() != SkuStatus.BORROWED) {
                continue;
            }
            if (!borrowDetailSkuRepository.existsOtherActiveConfirmedReservation(sku.getId(), detail.getId())) {
                count++;
            }
        }
        return count;
    }

    /**
     * Keep SKUs already physically with B (A→B). Hand assigned in-warehouse SKUs.
     * Fill remaining need from AVAILABLE warehouse stock only — never BORROWED/DAMAGED/LOST.
     * Extra AVAILABLE is assigned only after an A→B transfer ({@code alreadyHeld > 0});
     * a pure warehouse confirm still hands assigned in-warehouse SKUs only (no replacement).
     */
    private int fulfillSerialWarehouseHandover(BorrowRequestDetail detail, Equipment equipment,
                                              int requested, int alreadyHeld) {
        List<BorrowDetailSku> inWarehouse = new ArrayList<>();
        List<BorrowDetailSku> remove = new ArrayList<>();

        for (BorrowDetailSku ds : List.copyOf(detail.getAssignedSkus())) {
            EquipmentSku sku = ds.getEquipmentSku();
            if (sku != null && (sku.getStatus() == SkuStatus.RESERVED
                    || sku.getStatus() == SkuStatus.AVAILABLE)) {
                inWarehouse.add(ds);
            } else if (sku != null && sku.getStatus() == SkuStatus.BORROWED
                    && !borrowDetailSkuRepository.existsOtherActiveConfirmedReservation(
                            sku.getId(), detail.getId())) {
                // Physically transferred from A — keep.
            } else {
                remove.add(ds);
            }
        }

        log.info("[WAREHOUSE-HANDOVER][SERIAL] equipment='{}', alreadyHeld={}, inWarehouse={}, remove={}",
                equipment.getName(), alreadyHeld, inWarehouse.size(), remove.size());

        remove.forEach(detail.getAssignedSkus()::remove);

        int handed = 0;
        for (BorrowDetailSku ds : inWarehouse) {
            EquipmentSku sku = ds.getEquipmentSku();
            sku.setStatus(SkuStatus.BORROWED);
            skuRepository.save(sku);
            handed++;
        }

        java.util.Set<UUID> assignedIds = detail.getAssignedSkus().stream()
                .filter(ds -> ds.getEquipmentSku() != null)
                .map(ds -> ds.getEquipmentSku().getId())
                .collect(Collectors.toSet());

        int need = Math.max(0, requested - alreadyHeld - handed);
        if (need > 0 && alreadyHeld > 0) {
            List<EquipmentSku> extras = skuRepository.findTopNAvailableWithLock(
                    equipment.getId(), SkuStatus.AVAILABLE,
                    org.springframework.data.domain.PageRequest.of(0, need));
            if (extras == null) {
                extras = List.of();
            }
            for (EquipmentSku sku : extras) {
                if (handed + alreadyHeld >= requested) {
                    break;
                }
                if (sku.getStatus() != SkuStatus.AVAILABLE || assignedIds.contains(sku.getId())) {
                    continue;
                }
                if (borrowDetailSkuRepository.existsOtherActiveConfirmedReservation(sku.getId(), detail.getId())) {
                    continue;
                }
                sku.setStatus(SkuStatus.BORROWED);
                skuRepository.save(sku);
                detail.getAssignedSkus().add(BorrowDetailSku.builder()
                        .borrowRequestDetail(detail)
                        .equipmentSku(sku)
                        .build());
                assignedIds.add(sku.getId());
                handed++;
            }
        }

        if (handed > 0) {
            int prev = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(Math.max(0, prev - handed));
            log.info("[WAREHOUSE-HANDOVER][SERIAL] availableQty {} → {} (handed={})",
                    prev, equipment.getAvailableQuantity(), handed);
        }

        return handed;
    }

    /**
     * Deducts only the remaining shortage after A→B; never the units B already holds.
     */
    private int fulfillQuantityWarehouseHandover(BorrowRequestDetail detail,
                                                 Equipment equipment,
                                                 int originalQty,
                                                 int alreadyHeld) {
        int available = equipment.getAvailableQuantity();
        int need = Math.max(0, originalQty - alreadyHeld);
        int held = Math.min(need, Math.max(0, available));
        log.info("[WAREHOUSE-HANDOVER][QTY] equipment='{}', requested={}, alreadyHeld={}, need={}, available={}, held={}",
                equipment.getName(), originalQty, alreadyHeld, need, available, held);
        if (held > 0) {
            equipment.setAvailableQuantity(Math.max(0, available - held));
        }
        return held;
    }

    /**
     * Human-readable auto-cut note for warehouse / A→B shortage.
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

    /**
     * Rule 3 — A→B thiếu GOOD: cắt đơn B về số thực nhận, không bù từ kho.
     */
    public static String buildAbShortageReductionNote(int unmet, int originalQty, int held) {
        return String.format(
                "Đã giảm số lượng: bàn giao A→B thiếu %d thiết bị. "
                        + "Yêu cầu giảm từ %d xuống %d. Liên hệ admin tạo đơn khẩn cấp bổ sung.",
                unmet, originalQty, held);
    }

    /**
     * Rule 2 — hỏng/mất khi nhận A→B (kèm Rule 3 nếu còn thiếu GOOD).
     */
    public static String buildAbUnusableReductionNote(int unusable, int originalQty, int heldGood) {
        return String.format(
                "Đã giảm số lượng: %d thiết bị hỏng/mất khi nhận A→B. "
                        + "Yêu cầu giảm từ %d xuống %d. Liên hệ admin tạo đơn khẩn cấp bổ sung.",
                unusable, originalQty, heldGood);
    }

    public static String buildDisapproveNoteForZeroFulfillment(int originalQty, String context) {
        return String.format(
                "Tự động từ chối: không thể bàn giao thiết bị nào (yêu cầu %d). %s",
                originalQty,
                context);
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
        List<BorrowRequestDetail> activeConfirmed = borrowRequest.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .toList();
        if (activeConfirmed.isEmpty()) {
            return false;
        }

        boolean allHandedOver = activeConfirmed.stream()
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

    /**
     * When every line on an APPROVED request was auto-disapproved during handover,
     * reject the whole request.
     */
    public void resolveApprovedHandoverOutcome(BorrowRequest borrowRequest) {
        if (borrowRequest.getStatus() != BorrowStatus.APPROVED) {
            return;
        }
        List<BorrowRequestDetail> details = borrowRequest.getDetails();
        boolean anyActiveConfirmed = details.stream()
                .anyMatch(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin());
        if (anyActiveConfirmed) {
            return;
        }
        if (!details.stream().allMatch(BorrowRequestDetail::isDisapprovedByAdmin)) {
            return;
        }

        BorrowStatus previous = borrowRequest.getStatus();
        borrowRequest.setStatus(BorrowStatus.REJECTED);
        borrowRequestRepository.save(borrowRequest);
        log.info("All lines auto-disapproved after handover — borrow request REJECTED: id={}",
                borrowRequest.getId());
        borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.REJECTED,
                previous, BorrowStatus.REJECTED, null,
                "Tự động từ chối toàn bộ dòng thiết bị — không bàn giao được thiết bị nào.");
        borrowNotificationService.onRequestResolved(borrowRequest, previous);
    }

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
        detail.ensureOutstandingInitialized();
        int leftover = detail.effectiveOutstandingQuantity();
        int pending = detail.getQuantityBreakdown() == null ? 0
                : detail.getQuantityBreakdown().stream()
                .filter(BorrowReturnQuantityBreakdown::isPending)
                .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                .sum();
        if (pending > 0) {
            return Math.min(pending, leftover);
        }
        // Heal: return submitted but pending-return rows/flags missing.
        // Reconstruct only leftover still held by A — never A→B history
        // (GOOD transferred, or DAMAGED/LOST resolved by handover).
        if (detail.getReturnSubmittedAt() != null) {
            reconstructPendingWarehouseReturn(detail, leftover);
            return leftover;
        }
        return leftover;
    }

    /**
     * Rebuild the current warehouse-return batch from leftover outstanding only.
     * Historical A→B breakdown rows stay {@code pending=false} and are not summed.
     */
    private void reconstructPendingWarehouseReturn(BorrowRequestDetail detail, int leftover) {
        if (leftover <= 0 || detail.getQuantityBreakdown() == null) {
            return;
        }
        boolean hasPending = detail.getQuantityBreakdown().stream()
                .anyMatch(BorrowReturnQuantityBreakdown::isPending);
        if (hasPending) {
            return;
        }
        detail.getQuantityBreakdown().add(
                BorrowReturnQuantityBreakdown.builder()
                        .borrowRequestDetail(detail)
                        .condition(ItemCondition.GOOD)
                        .quantity(leftover)
                        .pending(true)
                        .build());
        log.info("[PENDING-RETURN-HEAL] reconstructed leftover warehouse return qty={} for detail={}",
                leftover, detail.getId());
    }
}
