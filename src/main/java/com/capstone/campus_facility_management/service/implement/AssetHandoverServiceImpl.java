package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.dto.request.handover.CreateHandoverRequest;
import com.capstone.campus_facility_management.dto.request.handover.CreateHandoverRequest.QuantityBreakdownRequest;
import com.capstone.campus_facility_management.dto.request.handover.CreateHandoverRequest.SkuConditionRequest;
import com.capstone.campus_facility_management.dto.request.handover.DecideHandoverRequest;
import com.capstone.campus_facility_management.dto.response.handover.AssetHandoverResponse;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest.HandoverStatus;
import com.capstone.campus_facility_management.entity.AssetHandoverSku;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.AssetHandoverRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.AssetHandoverService;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AssetHandoverServiceImpl implements AssetHandoverService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository detailRepository;
    private final AssetHandoverRepository handoverRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowOverdueServiceImpl overdueService;
    private final EquipmentSkuLogService skuLogService;
    private final UserRepository userRepository;
    private final EquipmentSkuRepository equipmentSkuRepository;
    private final EquipmentRepository equipmentRepository;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowerIncidentService borrowerIncidentService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;

    /** Result of transferring units from A → B before warehouse replacement. */
    private record HandoverTransferResult(int goodHeld, int shortage) {}

    // ─────────────────────────────────────────────────────────────────────────
    // Create handover (Borrower A)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public AssetHandoverResponse createHandover(UUID borrowRequestId, UUID requesterId,
                                                 CreateHandoverRequest req) {
        BorrowRequest fromBorrow = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));

        UUID createdBy = resolveHandoverCreator(requesterId, fromBorrow);
        // Must be OVERDUE
        if (fromBorrow.getStatus() != BorrowStatus.OVERDUE) {
            throw new BadRequestException("Chỉ có thể tạo yêu cầu bàn giao cho đơn đang OVERDUE.");
        }

        BorrowRequestDetail fromDetail = findDetail(fromBorrow, req.getFromDetailId());

        overdueService.validateAssetHandoverCreate(borrowRequestId, req.getFromDetailId());

        // No pending handover for same equipment
        boolean pendingExists = handoverRepository.existsByFromBorrowIdAndEquipmentIdAndStatus(
                borrowRequestId, fromDetail.getEquipment().getId(), HandoverStatus.PENDING);
        if (pendingExists) {
            throw new BadRequestException("Đã tồn tại yêu cầu bàn giao đang chờ xử lý cho thiết bị này.");
        }

        // Find next affected approved borrow
        List<BorrowRequestDetail> nextLines = detailRepository.findNextAffectedApprovedLines(
                fromDetail.getEquipment().getId(),
                borrowRequestId,
                fromBorrow.getExpectedBorrowDate(),
                fromBorrow.getExpectedReturnDate());
        if (nextLines.isEmpty()) {
            throw new BadRequestException("Không tìm thấy đơn APPROVED nào cần thiết bị này.");
        }

        BorrowRequestDetail toDetail = nextLines.get(0);
        BorrowRequest toBorrow = toDetail.getBorrowRequest();

        ManagementType type = fromDetail.getEquipment().getManagementType();

        AssetHandoverRequest handover;
        if (type == ManagementType.BY_QUANTITY) {
            handover = createQuantityHandover(req, fromBorrow, toBorrow, fromDetail, toDetail, createdBy);
        } else {
            handover = createSerialHandover(req, fromBorrow, toBorrow, fromDetail, toDetail, createdBy);
        }

        AssetHandoverRequest saved = handoverRepository.save(handover);
        log.info("Handover created: id={}, from={}, to={}", saved.getId(), borrowRequestId, toBorrow.getId());

        borrowNotificationService.onHandoverRequested(saved);
        return overdueService.toHandoverResponse(saved);
    }

    /**
     * Borrower A tạo trực tiếp; admin có thể tạo thay mặt A (ghi nhận createdBy = A).
     */
    private UUID resolveHandoverCreator(UUID requesterId, BorrowRequest fromBorrow) {
        if (fromBorrow.getRequesterId().equals(requesterId)) {
            return requesterId;
        }
        User requester = userRepository.findById(requesterId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + requesterId));
        if (!"admin".equalsIgnoreCase(requester.getRole())) {
            throw new BadRequestException("Bạn không có quyền tạo yêu cầu bàn giao cho đơn này.");
        }
        return fromBorrow.getRequesterId();
    }

    private AssetHandoverRequest createQuantityHandover(CreateHandoverRequest req,
                                                         BorrowRequest fromBorrow, BorrowRequest toBorrow,
                                                         BorrowRequestDetail fromDetail, BorrowRequestDetail toDetail,
                                                         UUID requesterId) {
        if (req.getTransferQuantity() == null || req.getTransferQuantity() <= 0) {
            throw new BadRequestException("Số lượng bàn giao phải > 0 (BY_QUANTITY).");
        }

        // C8: không vượt quá available transferable qty (= requestedQuantity of fromDetail,
        // vì đơn OVERDUE vẫn đang giữ đủ số lượng đó)
        if (req.getTransferQuantity() > fromDetail.getRequestedQuantity()) {
            throw new BadRequestException("Số lượng bàn giao (" + req.getTransferQuantity()
                    + ") vượt quá số lượng đang giữ (" + fromDetail.getRequestedQuantity() + ").");
        }

        // C9: không vượt quá số lượng B cần
        int bNeeded = toDetail.getRequestedQuantity();
        if (req.getTransferQuantity() > bNeeded) {
            throw new BadRequestException("Số lượng bàn giao (" + req.getTransferQuantity()
                    + ") vượt quá số lượng B cần (" + bNeeded + ").");
        }

        // Validate quantityBreakdown if provided
        int goodQty = 0, damagedQty = 0, lostQty = 0;
        if (req.getQuantityBreakdown() != null && !req.getQuantityBreakdown().isEmpty()) {
            int total = req.getQuantityBreakdown().stream()
                    .mapToInt(QuantityBreakdownRequest::getQuantity).sum();
            if (total != req.getTransferQuantity()) {
                throw new BadRequestException(
                        "Tổng tình trạng (" + total + ") phải bằng số lượng bàn giao (" + req.getTransferQuantity() + ").");
            }
            for (QuantityBreakdownRequest b : req.getQuantityBreakdown()) {
                switch (b.getCondition()) {
                    case GOOD    -> goodQty    += b.getQuantity();
                    case DAMAGED -> damagedQty += b.getQuantity();
                    case LOST    -> lostQty    += b.getQuantity();
                }
            }
        } else {
            // Default: all GOOD when no breakdown provided
            goodQty = req.getTransferQuantity();
        }

        return AssetHandoverRequest.builder()
                .fromBorrow(fromBorrow)
                .toBorrow(toBorrow)
                .fromDetail(fromDetail)
                .toDetail(toDetail)
                .equipment(fromDetail.getEquipment())
                .managementType(ManagementType.BY_QUANTITY)
                .transferQuantity(req.getTransferQuantity())
                .goodQuantity(goodQty)
                .damagedQuantity(damagedQty > 0 ? damagedQty : null)
                .lostQuantity(lostQty > 0 ? lostQty : null)
                .status(HandoverStatus.PENDING)
                .borrowerNote(req.getBorrowerNote())
                .createdBy(requesterId)
                .build();
    }

    private AssetHandoverRequest createSerialHandover(CreateHandoverRequest req,
                                                       BorrowRequest fromBorrow, BorrowRequest toBorrow,
                                                       BorrowRequestDetail fromDetail, BorrowRequestDetail toDetail,
                                                       UUID requesterId) {
        if (req.getSkuIds() == null || req.getSkuIds().isEmpty()) {
            throw new BadRequestException("Phải chọn ít nhất 1 SKU để bàn giao (BY_SERIAL).");
        }

        // C8: SKUs phải thuộc assignedSkus của fromDetail và còn BORROWED
        Set<UUID> assignedSkuIds = fromDetail.getAssignedSkus().stream()
                .map(ds -> ds.getEquipmentSku().getId())
                .collect(Collectors.toSet());

        for (UUID skuId : req.getSkuIds()) {
            if (!assignedSkuIds.contains(skuId)) {
                throw new BadRequestException("SKU " + skuId + " không thuộc đơn mượn này.");
            }
        }

        // C6: tất cả phải ở trạng thái BORROWED
        Map<UUID, EquipmentSku> skuMap = fromDetail.getAssignedSkus().stream()
                .collect(Collectors.toMap(
                        ds -> ds.getEquipmentSku().getId(),
                        BorrowDetailSku::getEquipmentSku));

        for (UUID skuId : req.getSkuIds()) {
            EquipmentSku sku = skuMap.get(skuId);
            if (sku == null || sku.getStatus() != SkuStatus.BORROWED) {
                throw new BadRequestException("SKU " + skuId + " không ở trạng thái có thể bàn giao (BORROWED).");
            }
        }

        // C9: số lượng SKU ≤ số lượng B cần
        if (req.getSkuIds().size() > toDetail.getRequestedQuantity()) {
            throw new BadRequestException("Số lượng SKU bàn giao (" + req.getSkuIds().size()
                    + ") vượt quá số lượng B cần (" + toDetail.getRequestedQuantity() + ").");
        }

        // Build skuId → condition map (default GOOD if not declared)
        Map<UUID, ItemCondition> conditionMap = new java.util.HashMap<>();
        if (req.getSkuConditions() != null) {
            for (SkuConditionRequest sc : req.getSkuConditions()) {
                if (sc.getSkuId() != null && sc.getCondition() != null) {
                    conditionMap.put(sc.getSkuId(), sc.getCondition());
                }
            }
        }

        List<AssetHandoverSku> handoverSkus = new ArrayList<>();
        AssetHandoverRequest handover = AssetHandoverRequest.builder()
                .fromBorrow(fromBorrow)
                .toBorrow(toBorrow)
                .fromDetail(fromDetail)
                .toDetail(toDetail)
                .equipment(fromDetail.getEquipment())
                .managementType(ManagementType.BY_SERIAL)
                .status(HandoverStatus.PENDING)
                .borrowerNote(req.getBorrowerNote())
                .createdBy(requesterId)
                .skus(handoverSkus)
                .build();

        for (UUID skuId : req.getSkuIds()) {
            EquipmentSku sku = skuMap.get(skuId);
            ItemCondition cond = conditionMap.getOrDefault(skuId, ItemCondition.GOOD);
            handoverSkus.add(AssetHandoverSku.builder()
                    .handoverRequest(handover)
                    .sku(sku)
                    .skuCode(sku.getSkuCode())
                    .condition(cond)
                    .build());
        }

        return handover;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Decide handover (Borrower B)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public AssetHandoverResponse decideHandover(UUID handoverId, UUID requesterId,
                                                 DecideHandoverRequest req) {
        AssetHandoverRequest handover = handoverRepository.findById(handoverId)
                .orElseThrow(() -> new ResourceNotFoundException("Handover request not found: " + handoverId));

        if (handover.getStatus() != HandoverStatus.PENDING) {
            throw new BadRequestException("Yêu cầu bàn giao không ở trạng thái PENDING.");
        }

        // B must be the requester of toBorrow
        if (!handover.getToBorrow().getRequesterId().equals(requesterId)) {
            throw new BadRequestException("Bạn không phải là người nhận bàn giao của yêu cầu này.");
        }

        if (req.isAccepted()) {
            processAccept(handover, requesterId, req);
        } else {
            processReject(handover, requesterId, req.getRejectReason());
        }

        AssetHandoverRequest saved = handoverRepository.save(handover);
        log.info("Handover {} decided: status={}", handoverId, saved.getStatus());

        if (req.isAccepted()) {
            borrowNotificationService.onHandoverAccepted(saved);
        } else {
            borrowNotificationService.onHandoverRejected(saved);
        }

        return overdueService.toHandoverResponse(saved);
    }

    /**
     * B chấp nhận: chuyển tài sản sang đơn B, hoàn tất đơn A.
     * B's declared conditions (from {@code req}) are the final authority for inventory updates.
     */
    private void processAccept(AssetHandoverRequest handover, UUID decidedBy, DecideHandoverRequest req) {
        handover.setStatus(HandoverStatus.ACCEPTED);
        handover.setDecidedAt(OffsetDateTime.now());
        handover.setDecidedBy(decidedBy);

        BorrowRequest fromBorrow = handover.getFromBorrow();
        BorrowRequest toBorrow = handover.getToBorrow();
        BorrowRequestDetail fromDetail = handover.getFromDetail();
        BorrowRequestDetail toDetail = handover.getToDetail();
        Equipment equipment = fromDetail.getEquipment();

        // ── Phase 1: Transfer GOOD → B; collect shortage (DAMAGED + LOST) ────
        log.info("[HANDOVER-ACCEPT] handover={}, equipment='{}', managementType={}, borrow={}",
                handover.getId(), equipment.getName(), handover.getManagementType(), toBorrow.getId());

        HandoverTransferResult transferResult;
        if (handover.getManagementType() == ManagementType.BY_SERIAL) {
            transferResult = transferSkus(handover, fromDetail, toDetail, decidedBy, req);
        } else {
            transferResult = transferQuantity(handover, fromDetail, toDetail, req);
            // Ghi nhận sự cố DAMAGED / LOST cho thiết bị BY_QUANTITY từ bàn giao A→B
            recordQuantityHandoverIncidents(fromBorrow, fromDetail, handover, decidedBy);
        }

        log.info("[HANDOVER-ACCEPT] phase1 complete: good={}, shortage={}",
                transferResult.goodHeld(), transferResult.shortage());

        // ── Phase 2: Warehouse replacement for shortage ───────────────────────
        log.info("[HANDOVER-PHASE2] START replace from warehouse: handover={}, shortage={}, managementType={}",
                handover.getId(), transferResult.shortage(), handover.getManagementType());
        int replaced = 0;
        if (transferResult.shortage() > 0) {
            if (handover.getManagementType() == ManagementType.BY_SERIAL) {
                replaced = assignReplacementSkus(toBorrow, toDetail, equipment, transferResult.shortage(), decidedBy);
            } else {
                // Exclude A's hold (zero + flush) and subtract GOOD already transferred,
                // so only true spare warehouse capacity is used for shortage replacement.
                int free = inventoryHelper.freeQuantityForHandoverReplacement(
                        equipment.getId(),
                        toBorrow.getExpectedBorrowDate(),
                        toBorrow.getExpectedReturnDate(),
                        toBorrow.getId(),
                        fromDetail,
                        transferResult.goodHeld());
                replaced = Math.min(transferResult.shortage(), free);
                log.info("[HANDOVER-PHASE2] BY_QUANTITY: shortage={}, freeWarehouse={}, replaced={}",
                        transferResult.shortage(), free, replaced);
            }
        } else {
            log.info("[HANDOVER-PHASE2] SKIP — no shortage (all GOOD), nothing to replace");
        }
        log.info("[HANDOVER-PHASE2] END: replaced={}/{}", replaced, transferResult.shortage());

        if (handover.getManagementType() == ManagementType.BY_QUANTITY && replaced > 0) {
            Equipment lockedEq = equipmentRepository.findByIdWithLock(equipment.getId())
                    .orElse(equipment);
            int prevAvail = lockedEq.getAvailableQuantity();
            lockedEq.setAvailableQuantity(Math.max(0, prevAvail - replaced));
            equipmentRepository.save(lockedEq);
            log.info("[HANDOVER-PHASE2] BY_QUANTITY availableQty {} → {} (warehouse replaced={})",
                    prevAvail, lockedEq.getAvailableQuantity(), replaced);
        }

        // ── Phase 3: Auto-cut if still unmet ─────────────────────────────────
        int unmet = transferResult.shortage() - replaced;
        // BY_SERIAL: goodHeld + replaced (matches BY_QUANTITY logic exactly — avoids
        // overcounting pre-existing RESERVED rows that admin reserved at approve-time).
        int held = transferResult.goodHeld() + replaced;
        int originalRequested = toDetail.getRequestedQuantity();

        log.info("[HANDOVER-PHASE3] START auto-cut check: handover={}, goodHeld={}, replaced={}, "
                        + "shortage={}, unmet={}, originalRequestedQty={}",
                handover.getId(), transferResult.goodHeld(), replaced,
                transferResult.shortage(), unmet, originalRequested);

        toDetail.setOutstandingQuantity(Math.max(0, held));

        if (unmet > 0) {
            // Auto-cut (including cut-to-zero) is a valid outcome; quantity >= 0 is allowed by DB.
            toDetail.setOriginalRequestedQuantity(originalRequested);
            toDetail.setRequestedQuantity(held);
            toDetail.setQuantityReductionNote(
                    BorrowInventoryHelper.buildReductionNote(unmet, originalRequested, held));
            log.warn("[HANDOVER-PHASE3] AUTOCUT applied: equipment='{}', originalQty={} → held={}, unmet={}",
                    equipment.getName(), originalRequested, held, unmet);
        } else {
            log.info("[HANDOVER-PHASE3] NO AUTOCUT — warehouse covered shortage (or no shortage). "
                    + "requestedQty stays {}", originalRequested);
        }

        // Always mark handover confirmed — auto-cut ensures no pending shortage remains.
        toDetail.setHandoverConfirmedByAdmin(true);
        detailRepository.save(toDetail);

        log.info("[HANDOVER-PHASE3] END: held={}, replaced={}, unmet={}, requestedQty={}, handoverConfirmed=true",
                held, replaced, unmet, toDetail.getRequestedQuantity());

        if (unmet > 0) {
            // Notify admin for info/audit (no action required — quantity already auto-cut).
            borrowNotificationService.onHandoverShortage(toBorrow, toDetail, unmet, equipment.getName());
            // Notify user — số lượng bị cắt giảm tự động
            borrowNotificationService.onQuantityAutoReduced(
                    toBorrow, toDetail, unmet, originalRequested, held, equipment.getName());
        } else if (replaced > 0) {
            // Replacement fully covered the shortage — notify user about replacement (no cut)
            borrowNotificationService.onEquipmentReplaced(toBorrow, toDetail, replaced, equipment.getName());
        }

        // BY_QUANTITY: record good/damaged/lost breakdown on A's detail so the UI
        // can render "Tốt: 3 · Hỏng: 1 · Mất: 1" — exactly like a return submission.
        // pending=false because the handover is already finalised (no admin confirmation needed).
        if (handover.getManagementType() == ManagementType.BY_QUANTITY) {
            int g = handover.getAcceptedGoodQuantity()    != null ? handover.getAcceptedGoodQuantity()    : transferResult.goodHeld();
            int d = handover.getAcceptedDamagedQuantity() != null ? handover.getAcceptedDamagedQuantity() : 0;
            int l = handover.getAcceptedLostQuantity()    != null ? handover.getAcceptedLostQuantity()    : 0;
            if (g > 0) fromDetail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(fromDetail).condition(ItemCondition.GOOD).quantity(g).pending(false).build());
            if (d > 0) fromDetail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(fromDetail).condition(ItemCondition.DAMAGED).quantity(d).pending(false).build());
            if (l > 0) fromDetail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(fromDetail).condition(ItemCondition.LOST).quantity(l).pending(false).build());
            log.info("[HANDOVER-ACCEPT] BY_QUANTITY breakdown recorded on A's detail: good={}, damaged={}, lost={}", g, d, l);
        }

        // A's detail: mark return confirmed + zero out outstanding (all units handed over)
        fromDetail.setReturnConfirmedByAdmin(true);
        fromDetail.setOutstandingQuantity(0);
        detailRepository.save(fromDetail);

        // Check if all details of fromBorrow are resolved
        boolean allFromResolved = fromBorrow.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .allMatch(BorrowRequestDetail::isReturnConfirmedByAdmin);

        if (allFromResolved) {
            BorrowStatus fromPrevious = fromBorrow.getStatus();
            fromBorrow.setStatus(BorrowStatus.RETURNED);
            fromBorrow.setActualReturnDate(OffsetDateTime.now());
            borrowRequestRepository.save(fromBorrow);
            log.info("Borrow {} completed via handover acceptance", fromBorrow.getId());
            borrowRequestHistoryService.record(fromBorrow, BorrowRequestHistoryAction.RETURNED,
                    fromPrevious, BorrowStatus.RETURNED, decidedBy,
                    "Hoàn tất đơn A qua chấp nhận bàn giao A→B.");
        }

        // B → BORROWED only when every confirmed line has been handed over
        boolean allToHandedOver = toBorrow.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .allMatch(BorrowRequestDetail::isHandoverConfirmedByAdmin);

        if (allToHandedOver) {
            BorrowStatus toPrevious = toBorrow.getStatus();
            toBorrow.setStatus(BorrowStatus.BORROWED);
            borrowRequestRepository.save(toBorrow);
            log.info("Borrow {} set to BORROWED — all lines handed over via A→B", toBorrow.getId());
            if (toPrevious != BorrowStatus.BORROWED) {
                borrowRequestHistoryService.record(toBorrow, BorrowRequestHistoryAction.HANDOVER_COLLECTED,
                        toPrevious, BorrowStatus.BORROWED, decidedBy,
                        "Nhận bàn giao A→B — đơn chuyển BORROWED.");
            }
        } else {
            // Stay APPROVED while remaining lines await warehouse (or further A→B) handover
            if (toBorrow.getStatus() != BorrowStatus.APPROVED) {
                toBorrow.setStatus(BorrowStatus.APPROVED);
            }
            borrowRequestRepository.save(toBorrow);
            log.info("Borrow {} remains APPROVED — pending lines still await handover", toBorrow.getId());
        }
    }

    /**
     * Transfers SKUs from A's detail to B's detail using <b>B's declared conditions</b> as
     * the final authority for inventory state.
     *
     * <ul>
     *   <li><b>GOOD (or null)</b>: removed from A, added to B; {@code sku.status = BORROWED}.</li>
     *   <li><b>DAMAGED</b>: kept on A as audit trail ({@code returnCondition=DAMAGED, returnConfirmedByAdmin=true});
     *       {@code sku.status = DAMAGED}; counts toward shortage for warehouse replacement.</li>
     *   <li><b>LOST</b>: kept on A as audit trail ({@code returnCondition=LOST, returnConfirmedByAdmin=true});
     *       {@code sku.status = LOST}; counts toward shortage for warehouse replacement.</li>
     * </ul>
     *
     * @return good units transferred to B and shortage count (DAMAGED + LOST) for warehouse replacement.
     */
    private HandoverTransferResult transferSkus(AssetHandoverRequest handover, BorrowRequestDetail fromDetail,
                               BorrowRequestDetail toDetail, UUID decidedBy, DecideHandoverRequest req) {

        // Build skuId → B's condition map from the request
        Map<UUID, ItemCondition> bConditionMap = req.getSkuConditions() == null
                ? Map.of()
                : req.getSkuConditions().stream()
                        .collect(Collectors.toMap(
                                DecideHandoverRequest.SkuConditionRequest::getSkuId,
                                DecideHandoverRequest.SkuConditionRequest::getCondition
                        ));

        // Build skuId → handoverSku for saving acceptedCondition
        Map<UUID, AssetHandoverSku> handoverSkuMap = handover.getSkus().stream()
                .collect(Collectors.toMap(hs -> hs.getSku().getId(), hs -> hs));

        Set<UUID> handoverSkuIds = handoverSkuMap.keySet();

        // SKUs from A's detail that are part of this handover
        List<BorrowDetailSku> toProcess = fromDetail.getAssignedSkus().stream()
                .filter(ds -> handoverSkuIds.contains(ds.getEquipmentSku().getId()))
                .toList();

        // Pre-compute existing SKU IDs in B's detail to avoid duplicates from time-slot reservation
        Set<UUID> existingToDetailSkuIds = toDetail.getAssignedSkus().stream()
                .filter(ds -> ds.getEquipmentSku() != null)
                .map(ds -> ds.getEquipmentSku().getId())
                .collect(Collectors.toSet());

        int goodCount = 0;
        int shortageCount = 0;

        for (BorrowDetailSku ds : toProcess) {
            EquipmentSku sku = ds.getEquipmentSku();

            // B's declared condition is final; fall back to A's condition, then GOOD
            AssetHandoverSku handoverSku = handoverSkuMap.get(sku.getId());
            ItemCondition bCondition = bConditionMap.getOrDefault(
                    sku.getId(),
                    handoverSku != null && handoverSku.getCondition() != null
                            ? handoverSku.getCondition()
                            : ItemCondition.GOOD
            );

            // Persist B's accepted condition for audit
            if (handoverSku != null) {
                handoverSku.setAcceptedCondition(bCondition);
            }

            if (bCondition == ItemCondition.LOST) {
                sku.setStatus(SkuStatus.LOST);
                equipmentSkuRepository.save(sku);
                // Keep on A as audit trail — mark condition + confirmed so it shows on A's return view
                ds.setReturnCondition(ItemCondition.LOST);
                ds.setReturnSubmittedAt(OffsetDateTime.now());
                ds.setReturnConfirmedByAdmin(true);
                // Remove from B's detail: B's borrow was approved with this serial pre-reserved
                // (same SKU assigned to both A and B because A's window already expired).
                // Phase 2 will add a replacement serial; keeping LOST here pollutes B's list.
                toDetail.getAssignedSkus().removeIf(
                        bds -> bds.getEquipmentSku() != null && bds.getEquipmentSku().getId().equals(sku.getId()));
                existingToDetailSkuIds.remove(sku.getId());
                skuLogService.logStatusChange(
                        sku, SkuStatus.BORROWED, SkuStatus.LOST, decidedBy,
                        SkuLogSource.ASSET_HANDOVER,
                        "Mất thiết bị — B xác nhận khi chấp nhận bàn giao từ đơn "
                                + fromDetail.getBorrowRequest().getId());
                log.warn("SKU {} confirmed LOST by B on handover {} — removed from B's detail, kept on A as audit trail",
                        sku.getId(), handover.getId());
                // Ghi nhận sự cố LOST cho A (người gây mất thiết bị)
                try {
                    borrowerIncidentService.recordLostFromSerial(fromDetail.getBorrowRequest(), fromDetail, ds, decidedBy);
                } catch (Exception ex) {
                    log.error("Failed to record LOST incident for sku={}: {}", sku.getId(), ex.getMessage());
                }
                shortageCount++;

            } else if (bCondition == ItemCondition.DAMAGED) {
                sku.setStatus(SkuStatus.DAMAGED);
                equipmentSkuRepository.save(sku);
                // Keep on A as audit trail — mark condition + confirmed so it shows on A's return view
                ds.setReturnCondition(ItemCondition.DAMAGED);
                ds.setReturnSubmittedAt(OffsetDateTime.now());
                ds.setReturnConfirmedByAdmin(true);
                // Remove from B's detail (same reason as LOST above).
                toDetail.getAssignedSkus().removeIf(
                        bds -> bds.getEquipmentSku() != null && bds.getEquipmentSku().getId().equals(sku.getId()));
                existingToDetailSkuIds.remove(sku.getId());
                skuLogService.logStatusChange(
                        sku, SkuStatus.BORROWED, SkuStatus.DAMAGED, decidedBy,
                        SkuLogSource.ASSET_HANDOVER,
                        "Hỏng thiết bị — B xác nhận khi chấp nhận bàn giao từ đơn "
                                + fromDetail.getBorrowRequest().getId());
                log.warn("SKU {} confirmed DAMAGED by B on handover {} — removed from B's detail, kept on A as audit trail",
                        sku.getId(), handover.getId());
                // Ghi nhận sự cố DAMAGED cho A (người gây hỏng thiết bị)
                try {
                    borrowerIncidentService.recordDamagedFromSerial(fromDetail.getBorrowRequest(), fromDetail, ds, decidedBy);
                } catch (Exception ex) {
                    log.error("Failed to record DAMAGED incident for sku={}: {}", sku.getId(), ex.getMessage());
                }
                shortageCount++;

            } else {
                // GOOD: transfer from A to B
                fromDetail.getAssignedSkus().remove(ds);
                sku.setStatus(SkuStatus.BORROWED);
                equipmentSkuRepository.save(sku);

                boolean alreadyInB = existingToDetailSkuIds.contains(sku.getId());
                if (!alreadyInB) {
                    BorrowDetailSku newAssignment = BorrowDetailSku.builder()
                            .borrowRequestDetail(toDetail)
                            .equipmentSku(sku)
                            .build();
                    toDetail.getAssignedSkus().add(newAssignment);
                    existingToDetailSkuIds.add(sku.getId());
                }

                skuLogService.logStatusChange(
                        sku, SkuStatus.BORROWED, SkuStatus.BORROWED, decidedBy,
                        SkuLogSource.ASSET_HANDOVER,
                        "Bàn giao từ đơn " + fromDetail.getBorrowRequest().getId()
                                + " sang đơn " + toDetail.getBorrowRequest().getId());
                goodCount++;
            }
        }

        log.info("Handover {}: {} GOOD to B, {} shortage (DAMAGED+LOST)",
                handover.getId(), goodCount, shortageCount);
        return new HandoverTransferResult(goodCount, shortageCount);
    }

    /**
     * Assigns replacement SKUs from warehouse for DAMAGED/LOST shortage on A→B handover.
     *
     * <h3>Algorithm (Chain of Responsibility — Phase 2)</h3>
     * <ol>
     *   <li>Uses {@code findAndLockAvailableSkusForReplacement} (AVAILABLE/RESERVED only)
     *       with a {@code shortage * 2} batch so that duplicates/skips never exhaust the quota.</li>
     *   <li>Iterates candidates; stops as soon as {@code assigned == shortage}.</li>
     *   <li>Skips SKUs already in B's detail or not in AVAILABLE/RESERVED state.</li>
     *   <li>Updates {@code equipment.availableQuantity} for every unit taken from warehouse (AVAILABLE or RESERVED).</li>
     * </ol>
     *
     * @return number of replacement SKUs actually assigned to B's detail.
     */
    private int assignReplacementSkus(BorrowRequest toBorrow, BorrowRequestDetail toDetail,
                                       Equipment equipment, int shortage, UUID decidedBy) {
        if (shortage <= 0) {
            return 0;
        }

        // Fetch shortage*2 candidates (AVAILABLE/RESERVED only) so that
        // duplicates/invalid rows don't exhaust the quota.
        int fetchSize = shortage * 2;
        List<EquipmentSku> candidates = inventoryHelper.findAndLockAvailableSkusForReplacement(
                equipment.getId(),
                toBorrow.getExpectedBorrowDate(),
                toBorrow.getExpectedReturnDate(),
                fetchSize);

        log.info("[HANDOVER-PHASE2] BY_SERIAL fetch candidates: shortage={}, fetchSize={}, equipment='{}', "
                        + "window=[{} → {}]",
                shortage, fetchSize, equipment.getName(),
                toBorrow.getExpectedBorrowDate(), toBorrow.getExpectedReturnDate());

        if (candidates.isEmpty()) {
            log.warn("[HANDOVER-PHASE2] BY_SERIAL: no warehouse candidates — cannot replace any of {}",
                    shortage);
            return 0;
        }

        log.info("[HANDOVER-PHASE2] BY_SERIAL: candidatesFetched={} — codes={}",
                candidates.size(),
                candidates.stream().map(EquipmentSku::getSkuCode).toList());

        Set<UUID> existingIds = toDetail.getAssignedSkus().stream()
                .filter(ds -> ds.getEquipmentSku() != null)
                .map(ds -> ds.getEquipmentSku().getId())
                .collect(Collectors.toSet());

        int assigned = 0;

        for (EquipmentSku sku : candidates) {
            if (assigned >= shortage) break;          // quota met — stop early
            if (sku == null) continue;
            if (existingIds.contains(sku.getId())) {
                log.info("[HANDOVER-PHASE2] skip sku={} — already on B's detail", sku.getSkuCode());
                continue;
            }

            SkuStatus prevStatus = sku.getStatus();
            if (prevStatus == SkuStatus.AVAILABLE) {
                sku.setStatus(SkuStatus.BORROWED);
            } else if (prevStatus == SkuStatus.RESERVED) {
                sku.setStatus(SkuStatus.BORROWED);
            } else {
                // Status changed between query and lock (race condition) — skip safely
                log.warn("[HANDOVER-PHASE2] skip sku={} — unexpected status={}", sku.getSkuCode(), prevStatus);
                continue;
            }

            equipmentSkuRepository.save(sku);
            toDetail.getAssignedSkus().add(BorrowDetailSku.builder()
                    .borrowRequestDetail(toDetail)
                    .equipmentSku(sku)
                    .build());
            existingIds.add(sku.getId());
            assigned++;

            log.info("[HANDOVER-PHASE2] REPLACED → assigned sku={} ({} → BORROWED) to borrow={}",
                    sku.getSkuCode(), prevStatus, toBorrow.getId());

            skuLogService.logStatusChange(
                    sku, prevStatus, SkuStatus.BORROWED, decidedBy,
                    SkuLogSource.ASSET_HANDOVER,
                    "Thay thế từ kho cho đơn " + toBorrow.getId() + " sau bàn giao A→B (DAMAGED/LOST)");
        }

        if (assigned > 0) {
            int prevAvailable = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(
                    Math.max(0, prevAvailable - assigned));
            equipmentRepository.save(equipment);
            log.info("[HANDOVER-PHASE2] availableQuantity {} → {} (warehouse units={})",
                    prevAvailable, equipment.getAvailableQuantity(), assigned);
        }

        log.info("[HANDOVER-PHASE2] BY_SERIAL complete: assigned={}/{}, borrow={}",
                assigned, shortage, toBorrow.getId());
        return assigned;
    }

    /**
     * Handles BY_QUANTITY handover using B's accepted quantities as the final authority.
     *
     * <p>Both DAMAGED and LOST units leave the usable pool via {@code availableQuantity}.
     * Booking capacity uses {@code usableCapacity = availableQuantity + physicallyOutstanding},
     * so reducing availableQuantity is enough to prevent future overbooking.
     */
    private HandoverTransferResult transferQuantity(AssetHandoverRequest handover, BorrowRequestDetail fromDetail,
                                   BorrowRequestDetail toDetail, DecideHandoverRequest req) {
        // B's accepted quantities (fall back to A's if B didn't supply)
        int acceptedGood    = req.getAcceptedGoodQuantity()    != null ? req.getAcceptedGoodQuantity()    : (handover.getGoodQuantity()    != null ? handover.getGoodQuantity()    : 0);
        int acceptedDamaged = req.getAcceptedDamagedQuantity() != null ? req.getAcceptedDamagedQuantity() : (handover.getDamagedQuantity() != null ? handover.getDamagedQuantity() : 0);
        int acceptedLost    = req.getAcceptedLostQuantity()    != null ? req.getAcceptedLostQuantity()    : (handover.getLostQuantity()    != null ? handover.getLostQuantity()    : 0);

        // Persist B's accepted breakdown on the handover entity
        handover.setAcceptedGoodQuantity(acceptedGood);
        handover.setAcceptedDamagedQuantity(acceptedDamaged);
        handover.setAcceptedLostQuantity(acceptedLost);

        // DAMAGED + LOST: permanently remove from usable pool.
        // totalQuantity is fixed (admin-set) and never auto-changed by code.
        // Only availableQuantity decreases so booking slots reflect the true capacity.
        int unserviceable = acceptedDamaged + acceptedLost;
        if (unserviceable > 0) {
            Equipment equipment = fromDetail.getEquipment();
            int prevAvailable = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(Math.max(0, prevAvailable - unserviceable));
            equipmentRepository.save(equipment);
            log.warn("[HANDOVER-ACCEPT] BY_QUANTITY: {} DAMAGED + {} LOST = {} unserviceable — "
                    + "availableQty {} → {} (totalQty={} unchanged)",
                    acceptedDamaged, acceptedLost, unserviceable,
                    prevAvailable, equipment.getAvailableQuantity(),
                    equipment.getTotalQuantity());
        }

        int shortage = acceptedDamaged + acceptedLost;
        log.info("BY_QUANTITY handover {}: good={}, shortage={} (damaged={}, lost={})",
                handover.getId(), acceptedGood, shortage, acceptedDamaged, acceptedLost);
        return new HandoverTransferResult(acceptedGood, shortage);
    }

    private void processReject(AssetHandoverRequest handover, UUID decidedBy, String rejectReason) {
        handover.setStatus(HandoverStatus.REJECTED);
        handover.setDecidedAt(OffsetDateTime.now());
        handover.setDecidedBy(decidedBy);
        handover.setRejectReason(rejectReason);
        // No inventory change — admin continues to coordinate
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Query
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<AssetHandoverResponse> getPendingHandoversForBorrowerB(UUID userId) {
        return handoverRepository.findPendingForBorrowerB(userId).stream()
                .map(overdueService::toHandoverResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetHandoverResponse> getHandoversForBorrow(UUID borrowRequestId) {
        return handoverRepository.findByFromBorrowId(borrowRequestId).stream()
                .map(overdueService::toHandoverResponse)
                .toList();
    }

    private BorrowRequestDetail findDetail(BorrowRequest request, UUID detailId) {
        return request.getDetails().stream()
                .filter(d -> d.getId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Detail not found in borrow request: " + detailId));
    }

    /**
     * Ghi nhận sự cố DAMAGED / LOST cho thiết bị BY_QUANTITY từ bàn giao A→B.
     * Sử dụng acceptedDamagedQuantity và acceptedLostQuantity đã được set trong handover entity
     * sau khi {@link #transferQuantity} chạy xong.
     */
    private void recordQuantityHandoverIncidents(BorrowRequest fromBorrow, BorrowRequestDetail fromDetail,
                                                  AssetHandoverRequest handover, UUID createdBy) {
        try {
            int damaged = handover.getAcceptedDamagedQuantity() != null ? handover.getAcceptedDamagedQuantity() : 0;
            int lost = handover.getAcceptedLostQuantity() != null ? handover.getAcceptedLostQuantity() : 0;
            if (damaged > 0) {
                borrowerIncidentService.recordDamagedFromQuantity(fromBorrow, fromDetail, damaged, createdBy);
            }
            if (lost > 0) {
                borrowerIncidentService.recordLostFromQuantity(fromBorrow, fromDetail, lost, createdBy);
            }
        } catch (Exception e) {
            log.error("Failed to record DAMAGED/LOST quantity incident for handover {}: {}",
                    handover.getId(), e.getMessage());
        }
    }
}
