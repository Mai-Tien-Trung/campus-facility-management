package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowExtensionResponse;
import com.capstone.campus_facility_management.entity.BorrowExtensionBlocker;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest.ExtensionStatus;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflict;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflict.ConflictStatus;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflictParticipant;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflictParticipant.ParticipantType;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowExtensionBlockerRepository;
import com.capstone.campus_facility_management.repository.BorrowExtensionRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.BorrowScheduleConflictRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowExtensionService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowExtensionServiceImpl implements BorrowExtensionService {

    private final BorrowExtensionRepository extensionRepository;
    private final BorrowExtensionBlockerRepository blockerRepository;
    private final BorrowScheduleConflictRepository conflictRepository;
    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository detailRepository;
    private final UserRepository userRepository;
    private final BorrowTimingProperties borrowTiming;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;
    private final BorrowInventoryHelper inventoryHelper;
    private final UserBlacklistService blacklistService;

    /** Trạng thái đơn mượn có ảnh hưởng tới tồn kho trong khung gia hạn. */
    private static final List<BorrowStatus> OVERLAP_STATUSES = List.of(
            BorrowStatus.DRAFT, BorrowStatus.PENDING, BorrowStatus.APPROVED, BorrowStatus.BORROWED,
            BorrowStatus.OVERDUE, BorrowStatus.RETURNING);

    // ─────────────────────────────────────────────────────────────────────────
    // Submit
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowExtensionResponse submitExtension(UUID borrowRequestId, UUID userId, BorrowExtensionRequestDto dto) {
        blacklistService.checkNotBlacklisted(userId, "gửi yêu cầu gia hạn mượn thiết bị");
        BorrowRequest borrow = loadOwnedBorrow(borrowRequestId, userId);
        OffsetDateTime newReturnDate = validateBasics(borrow, dto);

        if (extensionRepository.existsOpenByBorrowRequestId(borrowRequestId)) {
            throw new BadRequestException("Đơn mượn này đã có một yêu cầu gia hạn đang chờ xử lý.");
        }

        OffsetDateTime originalReturnDate = borrow.getExpectedReturnDate();

        BorrowExtensionRequest extension = extensionRepository.save(BorrowExtensionRequest.builder()
                .borrowRequest(borrow)
                .userId(userId)
                .originalReturnDate(originalReturnDate)
                .newReturnDate(newReturnDate)
                .reason(dto.getReason() != null ? dto.getReason().trim() : null)
                .status(ExtensionStatus.PENDING)
                .build());

        Classification c = classify(borrow, originalReturnDate, newReturnDate);
        applyClassification(extension, borrow, c);

        log.info("Extension submitted: id={}, borrow={}, outcome={}", extension.getId(), borrowRequestId, c.outcome);
        return toResponse(extension);
    }

    @Override
    @Transactional(readOnly = true)
    public BorrowExtensionResponse previewExtension(UUID borrowRequestId, UUID userId, BorrowExtensionRequestDto dto) {
        blacklistService.checkNotBlacklisted(userId, "xem trước yêu cầu gia hạn mượn thiết bị");
        BorrowRequest borrow = loadOwnedBorrow(borrowRequestId, userId);
        OffsetDateTime newReturnDate = validateBasics(borrow, dto);
        OffsetDateTime originalReturnDate = borrow.getExpectedReturnDate();

        Classification c = classify(borrow, originalReturnDate, newReturnDate);

        ExtensionStatus previewStatus = switch (c.outcome) {
            case APPROVE -> ExtensionStatus.APPROVED;
            case REJECT_HARD -> ExtensionStatus.REJECTED;
            case CONFLICT_PENDING -> ExtensionStatus.IN_CONFLICT;
            case WAIT_DRAFT -> ExtensionStatus.PENDING;
        };

        return BorrowExtensionResponse.builder()
                .borrowRequestId(borrowRequestId)
                .userId(userId)
                .originalReturnDate(originalReturnDate)
                .newReturnDate(newReturnDate)
                .reason(dto.getReason())
                .status(previewStatus)
                .rejectReason(c.outcome == Outcome.REJECT_HARD ? c.rejectReason : null)
                .blockingRequestCount(c.draftBlockerRequestIds.size())
                .message(messageFor(c.outcome))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BorrowExtensionResponse> getExtensionsForBorrow(UUID borrowRequestId, UUID userId) {
        BorrowRequest borrow = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));
        if (!borrow.getRequesterId().equals(userId)) {
            throw new BadRequestException("Bạn không có quyền xem gia hạn của đơn mượn này.");
        }
        return extensionRepository.findByBorrowRequestId(borrowRequestId).stream()
                .map(this::toResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Revalidation
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void revalidateWaitingExtensions(UUID finalizedBorrowRequestId) {
        List<BorrowExtensionBlocker> blockers =
                blockerRepository.findByBlockingBorrowRequestId(finalizedBorrowRequestId);
        if (blockers.isEmpty()) {
            return;
        }
        // Distinct extensions that were waiting on this borrow request.
        Set<UUID> extensionIds = new java.util.HashSet<>();
        for (BorrowExtensionBlocker b : blockers) {
            extensionIds.add(b.getExtension().getId());
        }
        for (UUID extensionId : extensionIds) {
            extensionRepository.findById(extensionId).ifPresent(this::revalidateIfBlockersCleared);
        }
    }

    @Override
    @Transactional
    public void revalidateAllWaiting() {
        List<BorrowExtensionRequest> pending = extensionRepository.findByStatus(ExtensionStatus.PENDING);
        for (BorrowExtensionRequest ext : pending) {
            revalidateIfBlockersCleared(ext);
        }
    }

    @Override
    @Transactional
    public void cancelOpenExtensionsForBorrow(UUID borrowRequestId, String reason) {
        List<BorrowExtensionRequest> extensions = extensionRepository.findByBorrowRequestId(borrowRequestId);
        for (BorrowExtensionRequest ext : extensions) {
            if (ext.getStatus() == ExtensionStatus.PENDING || ext.getStatus() == ExtensionStatus.IN_CONFLICT) {
                resolveOpenConflict(ext, null, reason);
                clearBlockers(ext);
                ext.setStatus(ExtensionStatus.REJECTED);
                ext.setRejectReason(reason);
                ext.setDecidedAt(OffsetDateTime.now());
                extensionRepository.save(ext);
                log.info("Extension {} auto-rejected: {}", ext.getId(), reason);
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Decisions from Conflict Management
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void applyExtensionApproval(UUID extensionId, UUID adminId, String note) {
        BorrowExtensionRequest ext = extensionRepository.findById(extensionId)
                .orElseThrow(() -> new ResourceNotFoundException("Extension not found: " + extensionId));
        if (ext.getStatus() == ExtensionStatus.APPROVED || ext.getStatus() == ExtensionStatus.REJECTED) {
            throw new BadRequestException("Yêu cầu gia hạn này đã được xử lý.");
        }
        BorrowRequest borrow = ext.getBorrowRequest();
        blacklistService.checkNotBlacklisted(
                borrow.getRequesterId(), "duyệt gia hạn mượn thiết bị");
        OffsetDateTime previousReturn = borrow.getExpectedReturnDate();
        borrow.setExpectedReturnDate(ext.getNewReturnDate());
        borrowRequestRepository.save(borrow);

        resolveOpenConflict(ext, adminId, note);
        clearBlockers(ext);
        ext.setStatus(ExtensionStatus.APPROVED);
        ext.setDecidedBy(adminId);
        ext.setDecidedAt(OffsetDateTime.now());
        extensionRepository.save(ext);
        log.info("Extension {} APPROVED by admin {}", extensionId, adminId);
        borrowRequestHistoryService.record(borrow, BorrowRequestHistoryAction.EXTENSION_APPROVED,
                borrow.getStatus(), borrow.getStatus(), adminId,
                "Gia hạn được duyệt. Ngày trả: " + previousReturn + " → " + ext.getNewReturnDate()
                        + (note != null && !note.isBlank() ? ". Ghi chú: " + note.trim() : ""));
        borrowNotificationService.onExtensionApproved(ext, true);
    }

    @Override
    @Transactional
    public void applyExtensionRejection(UUID extensionId, UUID adminId, String note) {
        BorrowExtensionRequest ext = extensionRepository.findById(extensionId)
                .orElseThrow(() -> new ResourceNotFoundException("Extension not found: " + extensionId));
        if (ext.getStatus() == ExtensionStatus.APPROVED || ext.getStatus() == ExtensionStatus.REJECTED) {
            throw new BadRequestException("Yêu cầu gia hạn này đã được xử lý.");
        }
        resolveOpenConflict(ext, adminId, note);
        clearBlockers(ext);
        ext.setStatus(ExtensionStatus.REJECTED);
        ext.setRejectReason(note);
        ext.setDecidedBy(adminId);
        ext.setDecidedAt(OffsetDateTime.now());
        extensionRepository.save(ext);
        log.info("Extension {} REJECTED by admin {}", extensionId, adminId);
        borrowNotificationService.onExtensionRejected(ext, true);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Core classification
    // ─────────────────────────────────────────────────────────────────────────

    private enum Outcome { APPROVE, REJECT_HARD, CONFLICT_PENDING, WAIT_DRAFT }

    private static final class ConflictBucket {
        Equipment equipment;
        OffsetDateTime windowStart;
        OffsetDateTime windowEnd;
        int bindingDemand;
        int pendingDemand;
        int myQty;
        final List<BorrowRequestDetail> pendingLines = new ArrayList<>();
    }

    private static final class Classification {
        Outcome outcome = Outcome.APPROVE;
        String rejectReason;
        final Set<UUID> draftBlockerRequestIds = new TreeSet<>();
        final List<ConflictBucket> conflicts = new ArrayList<>();
    }

    /**
     * Phân loại kết quả gia hạn dựa trên tồn kho trong khung [windowStart, windowEnd].
     * Ưu tiên: REJECT_HARD &gt; CONFLICT_PENDING &gt; WAIT_DRAFT &gt; APPROVE.
     *
     * <p>Cận windowEnd là <strong>đóng</strong> (inclusive): nếu đơn PENDING bắt đầu
     * đúng phút extension kết thúc thì cũng được tính là xung đột (xem query comment).</p>
     */
    private Classification classify(BorrowRequest borrow, OffsetDateTime windowStart, OffsetDateTime windowEnd) {
        // Chuẩn hoá về phút để tránh lệch giây/nano làm sót biên.
        windowStart = BorrowTimeWindowUtil.truncateToMinute(windowStart);
        windowEnd   = BorrowTimeWindowUtil.truncateToMinute(windowEnd);
        Classification result = new Classification();

        Map<UUID, Integer> myQtyByEquipment = new LinkedHashMap<>();
        Map<UUID, Equipment> equipmentById = new LinkedHashMap<>();
        for (BorrowRequestDetail line : borrow.getDetails()) {
            if (line.isDisapprovedByAdmin() || line.effectiveOutstandingQuantity() <= 0) {
                continue;
            }
            Equipment eq = line.getEquipment();
            myQtyByEquipment.merge(eq.getId(), line.effectiveOutstandingQuantity(), Integer::sum);
            equipmentById.putIfAbsent(eq.getId(), eq);
        }

        boolean anyHard = false;
        boolean anyConflict = false;
        boolean anyWait = false;
        List<String> hardMessages = new ArrayList<>();

        for (Map.Entry<UUID, Integer> entry : myQtyByEquipment.entrySet()) {
            UUID equipmentId = entry.getKey();
            int myQty = entry.getValue();
            Equipment equipment = equipmentById.get(equipmentId);
            int capacity = inventoryHelper.usableCapacity(equipment);

            // expectedReturn + buffer > windowStart  ≡  expectedReturn > windowStart - buffer
            OffsetDateTime windowStartMinusBuffer = BorrowTimeWindowUtil.truncateToMinute(
                    windowStart.minus(borrowTiming.getTurnover().getBufferTime()));
            List<BorrowRequestDetail> overlapping = detailRepository.findOverlappingLinesForExtension(
                    equipmentId, windowStartMinusBuffer, windowEnd, OVERLAP_STATUSES, borrow.getId());

            int bindingDemand = 0;
            int pendingDemand = 0;
            int draftDemand = 0;
            Set<UUID> draftReqIds = new TreeSet<>();
            List<BorrowRequestDetail> pendingLines = new ArrayList<>();

            for (BorrowRequestDetail line : overlapping) {
                BorrowStatus st = line.getBorrowRequest().getStatus();
                int qty = line.getRequestedQuantity();
                switch (st) {
                    case APPROVED, BORROWED, OVERDUE, RETURNING -> bindingDemand += qty;
                    case PENDING -> {
                        if (line.isConfirmedByAdmin()) {
                            bindingDemand += qty;
                        } else {
                            pendingDemand += qty;
                            pendingLines.add(line);
                        }
                    }
                    case DRAFT -> {
                        draftDemand += qty;
                        draftReqIds.add(line.getBorrowRequest().getId());
                    }
                    default -> { /* ignore */ }
                }
            }

            if (bindingDemand + myQty > capacity) {
                anyHard = true;
                hardMessages.add(equipment.getName() + " đã được đơn khác giữ chỗ trong khung gia hạn");
            } else if (bindingDemand + pendingDemand + myQty > capacity) {
                anyConflict = true;
                ConflictBucket bucket = new ConflictBucket();
                bucket.equipment = equipment;
                bucket.windowStart = windowStart;
                bucket.windowEnd = windowEnd;
                bucket.bindingDemand = bindingDemand;
                bucket.pendingDemand = pendingDemand;
                bucket.myQty = myQty;
                bucket.pendingLines.addAll(pendingLines);
                result.conflicts.add(bucket);
            } else if (bindingDemand + pendingDemand + draftDemand + myQty > capacity) {
                anyWait = true;
                result.draftBlockerRequestIds.addAll(draftReqIds);
            }
        }

        if (anyHard) {
            result.outcome = Outcome.REJECT_HARD;
            result.rejectReason = "Không thể gia hạn: " + String.join("; ", hardMessages) + ".";
            // A hard reject overrides conflicts/waits — no admin queue needed.
            result.conflicts.clear();
            result.draftBlockerRequestIds.clear();
        } else if (anyConflict) {
            result.outcome = Outcome.CONFLICT_PENDING;
            // Drafts are subsumed by the admin conflict decision.
            result.draftBlockerRequestIds.clear();
        } else if (anyWait) {
            result.outcome = Outcome.WAIT_DRAFT;
        } else {
            result.outcome = Outcome.APPROVE;
        }
        return result;
    }

    /** Áp dụng kết quả phân loại lên extension mới submit (hoặc đang revalidate). */
    private void applyClassification(BorrowExtensionRequest extension, BorrowRequest borrow, Classification c) {
        switch (c.outcome) {
            case APPROVE -> {
                OffsetDateTime previousReturn = borrow.getExpectedReturnDate();
                borrow.setExpectedReturnDate(extension.getNewReturnDate());
                borrowRequestRepository.save(borrow);
                extension.setStatus(ExtensionStatus.APPROVED);
                extension.setDecidedAt(OffsetDateTime.now());
                extensionRepository.save(extension);
                borrowRequestHistoryService.record(borrow, BorrowRequestHistoryAction.EXTENSION_APPROVED,
                        borrow.getStatus(), borrow.getStatus(), null,
                        "Gia hạn tự động duyệt. Ngày trả: " + previousReturn + " → " + extension.getNewReturnDate());
                borrowNotificationService.onExtensionApproved(extension, false);
            }
            case REJECT_HARD -> {
                extension.setStatus(ExtensionStatus.REJECTED);
                extension.setRejectReason(c.rejectReason);
                extension.setDecidedAt(OffsetDateTime.now());
                extensionRepository.save(extension);
                borrowNotificationService.onExtensionRejected(extension, false);
            }
            case CONFLICT_PENDING -> {
                extension.setStatus(ExtensionStatus.IN_CONFLICT);
                extensionRepository.save(extension);
                createConflict(extension, borrow, c);
                borrowNotificationService.onExtensionConflictOpened(extension);
            }
            case WAIT_DRAFT -> {
                extension.setStatus(ExtensionStatus.PENDING);
                extensionRepository.save(extension);
                saveBlockers(extension, c.draftBlockerRequestIds);
            }
        }
    }

    /** Revalidate một extension PENDING sau khi các đơn DRAFT chặn nó được finalize. */
    private void revalidateIfBlockersCleared(BorrowExtensionRequest extension) {
        if (extension.getStatus() != ExtensionStatus.PENDING) {
            return;
        }
        // Drop blockers that are no longer DRAFT.
        List<BorrowExtensionBlocker> blockers = blockerRepository.findByExtensionId(extension.getId());
        List<BorrowExtensionBlocker> stillBlocking = new ArrayList<>();
        for (BorrowExtensionBlocker b : blockers) {
            BorrowStatus st = borrowRequestRepository.findById(b.getBlockingBorrowRequestId())
                    .map(BorrowRequest::getStatus)
                    .orElse(null);
            if (st == BorrowStatus.DRAFT) {
                stillBlocking.add(b);
            } else {
                blockerRepository.delete(b);
            }
        }
        if (!stillBlocking.isEmpty()) {
            return; // still waiting on some DRAFTs
        }

        BorrowRequest borrow = extension.getBorrowRequest();
        // Extension only valid while borrow is still out.
        if (borrow.getStatus() != BorrowStatus.BORROWED) {
            rejectExtensionInternal(extension, "Đơn mượn không còn ở trạng thái đang mượn.");
            return;
        }
        try {
            blacklistService.checkNotBlacklisted(
                    borrow.getRequesterId(), "tự động duyệt gia hạn mượn thiết bị");
        } catch (BadRequestException ex) {
            rejectExtensionInternal(extension, ex.getMessage());
            return;
        }
        if (!extension.getNewReturnDate().isAfter(OffsetDateTime.now())) {
            rejectExtensionInternal(extension, "Ngày trả mong muốn đã ở quá khứ.");
            return;
        }

        Classification c = classify(borrow, extension.getOriginalReturnDate(), extension.getNewReturnDate());
        applyClassification(extension, borrow, c);
        log.info("Extension {} revalidated → {}", extension.getId(), c.outcome);
    }

    private void rejectExtensionInternal(BorrowExtensionRequest extension, String reason) {
        clearBlockers(extension);
        extension.setStatus(ExtensionStatus.REJECTED);
        extension.setRejectReason(reason);
        extension.setDecidedAt(OffsetDateTime.now());
        extensionRepository.save(extension);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Persistence helpers
    // ─────────────────────────────────────────────────────────────────────────

    private void saveBlockers(BorrowExtensionRequest extension, Set<UUID> draftRequestIds) {
        for (UUID draftId : draftRequestIds) {
            blockerRepository.save(BorrowExtensionBlocker.builder()
                    .extension(extension)
                    .blockingBorrowRequestId(draftId)
                    .build());
        }
    }

    private void clearBlockers(BorrowExtensionRequest extension) {
        List<BorrowExtensionBlocker> blockers = blockerRepository.findByExtensionId(extension.getId());
        if (!blockers.isEmpty()) {
            blockerRepository.deleteAll(blockers);
        }
    }

    private void createConflict(BorrowExtensionRequest extension, BorrowRequest borrow, Classification c) {
        for (ConflictBucket bucket : c.conflicts) {
            int effectiveSupply = Math.max(0,
                    inventoryHelper.usableCapacity(bucket.equipment) - bucket.bindingDemand);
            int totalDemand = bucket.pendingDemand + bucket.myQty;
            int shortage = Math.max(0, totalDemand - effectiveSupply);

            BorrowScheduleConflict conflict = BorrowScheduleConflict.builder()
                    .extension(extension)
                    .equipment(bucket.equipment)
                    .status(ConflictStatus.OPEN)
                    .overlapStart(bucket.windowStart)
                    .overlapEnd(bucket.windowEnd)
                    .shortage(shortage)
                    .totalDemand(totalDemand)
                    .effectiveSupply(effectiveSupply)
                    .build();

            // Extension side
            conflict.getParticipants().add(BorrowScheduleConflictParticipant.builder()
                    .conflict(conflict)
                    .participantType(ParticipantType.EXTENSION)
                    .borrowRequestId(borrow.getId())
                    .requestedQuantity(bucket.myQty)
                    .build());

            // Conflicting PENDING lines
            for (BorrowRequestDetail line : bucket.pendingLines) {
                conflict.getParticipants().add(BorrowScheduleConflictParticipant.builder()
                        .conflict(conflict)
                        .participantType(ParticipantType.PENDING_DETAIL)
                        .borrowRequestId(line.getBorrowRequest().getId())
                        .detailId(line.getId())
                        .requestedQuantity(line.getRequestedQuantity())
                        .build());
            }
            conflictRepository.save(conflict);
        }
    }

    private void resolveOpenConflict(BorrowExtensionRequest extension, UUID adminId, String note) {
        conflictRepository.findByExtensionIdAndStatus(extension.getId(), ConflictStatus.OPEN)
                .ifPresent(conflict -> {
                    conflict.setStatus(ConflictStatus.RESOLVED);
                    conflict.setResolvedBy(adminId);
                    conflict.setResolvedAt(OffsetDateTime.now());
                    conflict.setDecisionNote(note);
                    conflictRepository.save(conflict);
                });
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Validation helpers
    // ─────────────────────────────────────────────────────────────────────────

    private BorrowRequest loadOwnedBorrow(UUID borrowRequestId, UUID userId) {
        BorrowRequest borrow = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));
        if (!borrow.getRequesterId().equals(userId)) {
            throw new BadRequestException("Bạn chỉ có thể gia hạn đơn mượn của chính mình.");
        }
        return borrow;
    }

    private OffsetDateTime validateBasics(BorrowRequest borrow, BorrowExtensionRequestDto dto) {
        if (borrow.getStatus() != BorrowStatus.BORROWED) {
            throw new BadRequestException("Chỉ có thể gia hạn đơn đang ở trạng thái đang mượn (BORROWED).");
        }
        if (dto.getNewReturnDate() == null) {
            throw new BadRequestException("Ngày trả mới không được để trống.");
        }
        OffsetDateTime newReturnDate = BorrowTimeWindowUtil.truncateToMinute(dto.getNewReturnDate());
        OffsetDateTime now = OffsetDateTime.now();

        if (!newReturnDate.isAfter(borrow.getExpectedReturnDate())) {
            throw new BadRequestException("Ngày trả mới phải sau ngày trả hiện tại.");
        }
        if (!newReturnDate.isAfter(now)) {
            throw new BadRequestException("Ngày trả mới phải ở tương lai.");
        }
        OffsetDateTime deadline = borrow.getExpectedReturnDate().minus(borrowTiming.getExtension().getSubmitBefore());
        if (now.isAfter(deadline)) {
            throw new BadRequestException(
                    "Yêu cầu gia hạn phải được gửi trước hạn trả ít nhất "
                            + borrowTiming.getExtension().getSubmitBefore().toHours() + " giờ.");
        }
        return newReturnDate;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Mapper
    // ─────────────────────────────────────────────────────────────────────────

    private BorrowExtensionResponse toResponse(BorrowExtensionRequest ext) {
        User requester = userRepository.findById(ext.getUserId()).orElse(null);
        int blockerCount = ext.getStatus() == ExtensionStatus.PENDING
                ? blockerRepository.findByExtensionId(ext.getId()).size() : 0;
        UUID conflictId = ext.getStatus() == ExtensionStatus.IN_CONFLICT
                ? conflictRepository.findByExtensionIdAndStatus(ext.getId(), ConflictStatus.OPEN)
                        .map(BorrowScheduleConflict::getId).orElse(null)
                : null;

        return BorrowExtensionResponse.builder()
                .id(ext.getId())
                .borrowRequestId(ext.getBorrowRequest() != null ? ext.getBorrowRequest().getId() : null)
                .userId(ext.getUserId())
                .requesterName(requester != null ? requester.getFullName() : null)
                .requesterEmail(requester != null ? requester.getEmail() : null)
                .eventPurpose(ext.getBorrowRequest() != null ? ext.getBorrowRequest().getEventPurpose() : null)
                .originalReturnDate(ext.getOriginalReturnDate())
                .newReturnDate(ext.getNewReturnDate())
                .reason(ext.getReason())
                .status(ext.getStatus())
                .rejectReason(ext.getRejectReason())
                .decidedAt(ext.getDecidedAt())
                .decidedBy(ext.getDecidedBy())
                .createdAt(ext.getCreatedAt())
                .blockingRequestCount(blockerCount)
                .conflictId(conflictId)
                .message(messageForStatus(ext.getStatus()))
                .build();
    }

    private String messageFor(Outcome outcome) {
        return switch (outcome) {
            case APPROVE -> "Gia hạn thành công.";
            case REJECT_HARD -> "Không thể gia hạn do trùng lịch với đơn đã được duyệt.";
            case CONFLICT_PENDING -> "Yêu cầu gia hạn đang chờ admin giải quyết xung đột.";
            case WAIT_DRAFT -> "Yêu cầu gia hạn đang chờ các đơn mượn nháp được xử lý.";
        };
    }

    private String messageForStatus(ExtensionStatus status) {
        return switch (status) {
            case APPROVED -> "Gia hạn thành công.";
            case REJECTED -> "Yêu cầu gia hạn đã bị từ chối.";
            case IN_CONFLICT -> "Yêu cầu gia hạn đang chờ admin giải quyết xung đột.";
            case PENDING -> "Yêu cầu gia hạn đang chờ các đơn mượn nháp được xử lý.";
        };
    }
}
