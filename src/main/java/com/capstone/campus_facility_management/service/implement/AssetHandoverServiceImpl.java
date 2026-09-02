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
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.AssetHandoverRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.service.AssetHandoverService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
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
    private final EquipmentSkuRepository equipmentSkuRepository;
    private final EquipmentRepository equipmentRepository;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowerIncidentService borrowerIncidentService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;
    private final UserBlacklistService blacklistService;
    private final BorrowTimingProperties borrowTiming;

    /** Result of transferring units from A → B. Shortage is auto-cut, never replaced. */
    private record HandoverTransferResult(int goodHeld, int shortage) {}

    // ─────────────────────────────────────────────────────────────────────────
    // Create handover (Borrower A)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public AssetHandoverResponse createHandover(UUID borrowRequestId, UUID requesterId,
                                                 CreateHandoverRequest req) {
        blacklistService.checkNotBlacklisted(
                requesterId, "tạo yêu cầu bàn giao thiết bị mới");
        BorrowRequest fromBorrow = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));

        if (!fromBorrow.getRequesterId().equals(requesterId)) {
            throw new BadRequestException("Chỉ người mượn của đơn này mới có thể tạo yêu cầu bàn giao.");
        }
        UUID createdBy = requesterId;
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
                BorrowTimeWindowUtil.plusBuffer(
                        fromBorrow.getExpectedReturnDate(), borrowTiming.getTurnover().getBufferTime()));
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
            // Nhận bàn giao đồng nghĩa bắt đầu quyền sử dụng thiết bị. Người bị
            // hạn chế vẫn được từ chối yêu cầu để không bị mắc kẹt trong luồng.
            blacklistService.checkNotBlacklisted(
                    requesterId, "chấp nhận bàn giao và bắt đầu sử dụng thiết bị");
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

        fromDetail.ensureOutstandingInitialized();
        int aBefore = fromDetail.effectiveOutstandingQuantity();

        int held = transferResult.goodHeld();
        int unusable = transferResult.shortage();
        int originalRequested = toDetail.getRequestedQuantity();
        int afterUnusableCut = Math.max(0, originalRequested - unusable);
        int remainingNeed = Math.max(0, afterUnusableCut - held);

        log.info("[HANDOVER-PHASE3] START: handover={}, goodHeld={}, unusable={}, "
                        + "originalRequestedQty={}, remainingNeed={}",
                handover.getId(), held, unusable, originalRequested, remainingNeed);

        if (afterUnusableCut == 0 && held == 0) {
            inventoryHelper.disapproveLineDueToZeroFulfillment(toDetail, originalRequested,
                    BorrowInventoryHelper.buildDisapproveNoteForZeroFulfillment(originalRequested,
                            "Thiết bị từ đơn quá hạn không còn đủ điều kiện sử dụng."));
            detailRepository.save(toDetail);
            log.warn("[HANDOVER-PHASE3] AUTO-DISAPPROVE: equipment='{}', originalQty={}",
                    equipment.getName(), originalRequested);
        } else {
            toDetail.setOutstandingQuantity(Math.max(0, held));

            if (remainingNeed > 0) {
                // Rule 3: thiếu GOOD từ A — cắt về số thực nhận, không bù kho.
                int totalUnmet = originalRequested - held;
                toDetail.setOriginalRequestedQuantity(originalRequested);
                toDetail.setRequestedQuantity(held);
                toDetail.setQuantityReductionNote(
                        unusable > 0
                                ? BorrowInventoryHelper.buildAbUnusableReductionNote(
                                        totalUnmet, originalRequested, held)
                                : BorrowInventoryHelper.buildAbShortageReductionNote(
                                        totalUnmet, originalRequested, held));
                toDetail.setHandoverConfirmedByAdmin(true);
                detailRepository.save(toDetail);
                borrowNotificationService.onHandoverShortage(
                        toBorrow, toDetail, totalUnmet, equipment.getName());
                borrowNotificationService.onQuantityAutoReduced(
                        toBorrow, toDetail, totalUnmet, originalRequested, held, equipment.getName());
                log.warn("[HANDOVER-PHASE3] Rule3 AB shortage: equipment='{}', {} → {}, unmet={}",
                        equipment.getName(), originalRequested, held, totalUnmet);
            } else if (unusable > 0) {
                // Rule 2: hỏng/mất — cắt N, đủ GOOD từ A.
                toDetail.setOriginalRequestedQuantity(originalRequested);
                toDetail.setRequestedQuantity(afterUnusableCut);
                toDetail.setOutstandingQuantity(afterUnusableCut);
                toDetail.setQuantityReductionNote(
                        BorrowInventoryHelper.buildAbUnusableReductionNote(
                                unusable, originalRequested, held));
                toDetail.setHandoverConfirmedByAdmin(true);
                detailRepository.save(toDetail);
                borrowNotificationService.onHandoverShortage(
                        toBorrow, toDetail, unusable, equipment.getName());
                borrowNotificationService.onQuantityAutoReduced(
                        toBorrow, toDetail, unusable, originalRequested, held, equipment.getName());
                log.warn("[HANDOVER-PHASE3] Rule2 AB unusable: equipment='{}', originalQty={} → {}, unusable={}",
                        equipment.getName(), originalRequested, afterUnusableCut, unusable);
            } else {
                // Đủ GOOD, không hỏng/mất.
                toDetail.setHandoverConfirmedByAdmin(true);
                detailRepository.save(toDetail);
            }

            log.info("[HANDOVER-PHASE3] END: held={}, remainingNeed={}, requestedQty={}, handoverConfirmed={}",
                    held, remainingNeed, toDetail.getRequestedQuantity(), toDetail.isHandoverConfirmedByAdmin());
        }

        // BY_QUANTITY: record good/damaged/lost breakdown on A's detail so the UI
        // can render "Tốt: 3 · Hỏng: 1 · Mất: 1" — exactly like a return submission.
        // pending=true for DAMAGED so admin confirms via the existing RETURNING flow.
        // GOOD/LOST history is already final (pending=false).
        if (handover.getManagementType() == ManagementType.BY_QUANTITY) {
            int g = handover.getAcceptedGoodQuantity()    != null ? handover.getAcceptedGoodQuantity()    : transferResult.goodHeld();
            int d = handover.getAcceptedDamagedQuantity() != null ? handover.getAcceptedDamagedQuantity() : 0;
            int l = handover.getAcceptedLostQuantity()    != null ? handover.getAcceptedLostQuantity()    : 0;
            if (g > 0) fromDetail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(fromDetail).condition(ItemCondition.GOOD).quantity(g).pending(false).build());
            if (d > 0) fromDetail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(fromDetail).condition(ItemCondition.DAMAGED).quantity(d).pending(true).build());
            if (l > 0) fromDetail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(fromDetail).condition(ItemCondition.LOST).quantity(l).pending(false).build());
            log.info("[HANDOVER-ACCEPT] BY_QUANTITY breakdown recorded on A's detail: good={}, damaged={}, lost={}", g, d, l);
        }

        int transferredFromA = held + unusable;
        int aRemaining = Math.max(0, aBefore - transferredFromA);
        boolean damagedPending = damagedPendingQuantity(handover, fromDetail) > 0;
        fromDetail.setOutstandingQuantity(aRemaining);
        fromDetail.setReturnConfirmedByAdmin(aRemaining == 0 && !damagedPending);
        if (damagedPending) {
            fromDetail.setReturnSubmittedAt(OffsetDateTime.now());
        }
        detailRepository.save(fromDetail);
        log.info("[HANDOVER-ACCEPT] A leftover: before={}, transferred={}, remaining={}, damagedPending={}",
                aBefore, transferredFromA, aRemaining, damagedPending);

        boolean allFromResolved = fromBorrow.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .allMatch(BorrowRequestDetail::isReturnConfirmedByAdmin);

        if (damagedPending) {
            BorrowStatus fromPrevious = fromBorrow.getStatus();
            fromBorrow.setStatus(BorrowStatus.RETURNING);
            borrowRequestRepository.save(fromBorrow);
            if (fromPrevious != BorrowStatus.RETURNING) {
                borrowRequestHistoryService.record(fromBorrow, BorrowRequestHistoryAction.RETURN_SUBMITTED,
                        fromPrevious, BorrowStatus.RETURNING, decidedBy,
                        "B báo hỏng khi nhận bàn giao A→B — chờ admin xác nhận.");
            }
            borrowNotificationService.onReturnSubmitted(fromBorrow);
            log.info("Borrow {} set RETURNING — A→B DAMAGED awaits admin confirmation", fromBorrow.getId());
        } else if (allFromResolved) {
            BorrowStatus fromPrevious = fromBorrow.getStatus();
            fromBorrow.setStatus(BorrowStatus.RETURNED);
            fromBorrow.setActualReturnDate(OffsetDateTime.now());
            borrowRequestRepository.save(fromBorrow);
            log.info("Borrow {} completed via handover acceptance", fromBorrow.getId());
            borrowRequestHistoryService.record(fromBorrow, BorrowRequestHistoryAction.RETURNED,
                    fromPrevious, BorrowStatus.RETURNED, decidedBy,
                    "Hoàn tất đơn A qua chấp nhận bàn giao A→B.");
        } else {
            log.info("Borrow {} remains {} — leftover outstanding must be returned manually",
                    fromBorrow.getId(), fromBorrow.getStatus());
        }

        // B → BORROWED when every confirmed line has been handed over (A→B + auto warehouse)
        if (toDetail.isDisapprovedByAdmin()) {
            inventoryHelper.resolveApprovedHandoverOutcome(toBorrow);
        } else if (!inventoryHelper.promoteToBorrowedIfFullyHandedOver(toBorrow)) {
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
     *   <li><b>DAMAGED</b>: kept on A pending admin confirmation (SKU stays BORROWED,
     *       {@code returnCondition=DAMAGED, returnConfirmedByAdmin=false}); counts toward shortage (auto-cut).</li>
     *   <li><b>LOST</b>: kept on A as audit trail ({@code returnCondition=LOST, returnConfirmedByAdmin=true});
     *       {@code sku.status = LOST}; counts toward shortage (auto-cut).</li>
     * </ul>
     *
     * @return good units transferred to B and shortage count (DAMAGED + LOST).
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
                // Keep LOST off B's list — shortage is auto-cut, not replaced.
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
                // Keep SKU BORROWED until admin confirms — same RETURNING pending pattern.
                ds.setReturnCondition(ItemCondition.DAMAGED);
                ds.setLecturerReturnCondition(ItemCondition.DAMAGED);
                ds.setReturnSubmittedAt(OffsetDateTime.now());
                ds.setReturnConfirmedByAdmin(false);
                toDetail.getAssignedSkus().removeIf(
                        bds -> bds.getEquipmentSku() != null && bds.getEquipmentSku().getId().equals(sku.getId()));
                existingToDetailSkuIds.remove(sku.getId());
                log.warn("SKU {} reported DAMAGED by B on handover {} — pending admin confirmation (status stays BORROWED)",
                        sku.getId(), handover.getId());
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
     * Handles BY_QUANTITY handover using B's accepted quantities as the final authority.
     *
     * <p>LOST units leave the usable pool immediately via {@code availableQuantity}.
     * DAMAGED units wait for admin confirmation before the same reduction.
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

        // LOST leaves the usable pool immediately. DAMAGED waits for admin confirmation.
        int unserviceable = acceptedLost;
        if (unserviceable > 0) {
            Equipment equipment = fromDetail.getEquipment();
            int prevAvailable = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(Math.max(0, prevAvailable - unserviceable));
            equipmentRepository.save(equipment);
            log.warn("[HANDOVER-ACCEPT] BY_QUANTITY: {} LOST unserviceable immediately "
                    + "({} DAMAGED pending admin) — availableQty {} → {} (totalQty={} unchanged)",
                    acceptedLost, acceptedDamaged,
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
     * Ghi nhận sự cố LOST cho thiết bị BY_QUANTITY từ bàn giao A→B.
     * DAMAGED waits for admin confirmation via {@link #finalizeReportedDamaged}.
     */
    private void recordQuantityHandoverIncidents(BorrowRequest fromBorrow, BorrowRequestDetail fromDetail,
                                                  AssetHandoverRequest handover, UUID createdBy) {
        try {
            int lost = handover.getAcceptedLostQuantity() != null ? handover.getAcceptedLostQuantity() : 0;
            if (lost > 0) {
                borrowerIncidentService.recordLostFromQuantity(fromBorrow, fromDetail, lost, createdBy);
            }
        } catch (Exception e) {
            log.error("Failed to record LOST quantity incident for handover {}: {}",
                    handover.getId(), e.getMessage());
        }
    }

    private int damagedPendingQuantity(AssetHandoverRequest handover, BorrowRequestDetail fromDetail) {
        if (handover.getManagementType() == ManagementType.BY_SERIAL) {
            return (int) fromDetail.getAssignedSkus().stream()
                    .filter(ds -> ds.getReturnCondition() == ItemCondition.DAMAGED
                            && !ds.isReturnConfirmedByAdmin()
                            && ds.getEquipmentSku() != null
                            && ds.getEquipmentSku().getStatus() == SkuStatus.BORROWED)
                    .count();
        }
        return handover.getAcceptedDamagedQuantity() != null ? handover.getAcceptedDamagedQuantity() : 0;
    }

    @Override
    @Transactional(readOnly = true)
    public int unfinalizedReportedDamagedQuantity(BorrowRequestDetail fromDetail) {
        if (fromDetail == null || fromDetail.getId() == null) {
            return 0;
        }
        List<AssetHandoverRequest> accepted = handoverRepository
                .findByFromDetail_IdAndStatus(fromDetail.getId(), HandoverStatus.ACCEPTED);
        int total = 0;
        for (AssetHandoverRequest h : accepted) {
            total += unfinalizedDamagedOnHandover(h, fromDetail);
        }
        return total;
    }

    @Override
    @Transactional
    public int finalizeReportedDamaged(BorrowRequestDetail fromDetail, UUID adminId) {
        int pending = unfinalizedReportedDamagedQuantity(fromDetail);
        if (pending <= 0) {
            return 0;
        }
        Equipment equipment = equipmentRepository.findById(fromDetail.getEquipment().getId())
                .orElse(fromDetail.getEquipment());
        int finalized = 0;

        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            for (BorrowDetailSku ds : fromDetail.getAssignedSkus()) {
                EquipmentSku sku = ds.getEquipmentSku();
                if (sku == null
                        || ds.getReturnCondition() != ItemCondition.DAMAGED
                        || ds.isReturnConfirmedByAdmin()
                        || sku.getStatus() != SkuStatus.BORROWED) {
                    continue;
                }
                if (!isAcceptedHandoverDamagedSku(fromDetail.getId(), sku.getId())) {
                    continue;
                }
                SkuStatus from = sku.getStatus();
                sku.setStatus(SkuStatus.DAMAGED);
                equipmentSkuRepository.save(sku);
                ds.setReturnConfirmedByAdmin(true);
                ds.setReturnSubmittedAt(null);
                skuLogService.logStatusChange(
                        sku, from, SkuStatus.DAMAGED, adminId,
                        SkuLogSource.ASSET_HANDOVER,
                        "Admin xác nhận hỏng từ bàn giao A→B — đơn "
                                + fromDetail.getBorrowRequest().getId());
                try {
                    borrowerIncidentService.recordDamagedFromSerial(
                            fromDetail.getBorrowRequest(), fromDetail, ds, adminId);
                } catch (Exception ex) {
                    log.error("Failed to record DAMAGED incident for sku={}: {}", sku.getId(), ex.getMessage());
                }
                finalized++;
            }
        } else {
            int damagedQty = fromDetail.getQuantityBreakdown() == null ? 0
                    : fromDetail.getQuantityBreakdown().stream()
                    .filter(b -> b.isPending() && b.getCondition() == ItemCondition.DAMAGED)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
            if (damagedQty > 0) {
                int prev = equipment.getAvailableQuantity();
                equipment.setAvailableQuantity(Math.max(0, prev - damagedQty));
                equipmentRepository.save(equipment);
                log.warn("[HANDOVER-DAMAGE-CONFIRM] BY_QUANTITY damaged={} — availableQty {} → {}",
                        damagedQty, prev, equipment.getAvailableQuantity());
                try {
                    borrowerIncidentService.recordDamagedFromQuantity(
                            fromDetail.getBorrowRequest(), fromDetail, damagedQty, adminId);
                } catch (Exception ex) {
                    log.error("Failed to record DAMAGED quantity incident for detail={}: {}",
                            fromDetail.getId(), ex.getMessage());
                }
                fromDetail.getQuantityBreakdown().stream()
                        .filter(b -> b.isPending() && b.getCondition() == ItemCondition.DAMAGED)
                        .forEach(b -> b.setPending(false));
                finalized = damagedQty;
            }
        }

        boolean stillPending = fromDetail.getAssignedSkus().stream()
                .anyMatch(s -> s.getReturnSubmittedAt() != null && !s.isReturnConfirmedByAdmin())
                || (fromDetail.getQuantityBreakdown() != null
                && fromDetail.getQuantityBreakdown().stream().anyMatch(BorrowReturnQuantityBreakdown::isPending));
        if (!stillPending) {
            fromDetail.setReturnSubmittedAt(null);
        }
        // leftover 0 + pending DAMAGED used returnSubmittedAt to skip outstanding heal.
        // Confirm leftover from the stored column before that flag is cleared.
        if (fromDetail.getOutstandingQuantity() <= 0 && !stillPending) {
            fromDetail.setOutstandingQuantity(0);
            fromDetail.setReturnConfirmedByAdmin(true);
        }
        detailRepository.save(fromDetail);
        log.info("[HANDOVER-DAMAGE-CONFIRM] detail={} finalized={} remainingOutstanding={}",
                fromDetail.getId(), finalized, fromDetail.getOutstandingQuantity());
        return finalized;
    }

    private int unfinalizedDamagedOnHandover(AssetHandoverRequest h, BorrowRequestDetail fromDetail) {
        if (h.getManagementType() == ManagementType.BY_SERIAL) {
            return (int) h.getSkus().stream()
                    .filter(hs -> hs.getAcceptedCondition() == ItemCondition.DAMAGED)
                    .filter(hs -> hs.getSku() != null && hs.getSku().getStatus() == SkuStatus.BORROWED)
                    .count();
        }
        int accepted = h.getAcceptedDamagedQuantity() != null ? h.getAcceptedDamagedQuantity() : 0;
        if (accepted <= 0) {
            return 0;
        }
        int pendingDamaged = fromDetail.getQuantityBreakdown() == null ? 0
                : fromDetail.getQuantityBreakdown().stream()
                .filter(b -> b.isPending() && b.getCondition() == ItemCondition.DAMAGED)
                .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                .sum();
        return Math.min(accepted, pendingDamaged);
    }

    private boolean isAcceptedHandoverDamagedSku(UUID fromDetailId, UUID skuId) {
        return handoverRepository.findByFromDetail_IdAndStatus(fromDetailId, HandoverStatus.ACCEPTED)
                .stream()
                .flatMap(h -> h.getSkus().stream())
                .anyMatch(hs -> hs.getSku() != null
                        && hs.getSku().getId().equals(skuId)
                        && hs.getAcceptedCondition() == ItemCondition.DAMAGED);
    }
}
