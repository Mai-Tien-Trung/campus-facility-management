package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.dto.response.borrow.DueSoonBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.AssetHandoverResponse;
import com.capstone.campus_facility_management.dto.response.handover.HandoverSkuResponse;
import com.capstone.campus_facility_management.dto.response.handover.NextAffectedBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse.OverdueEquipmentLine;
import com.capstone.campus_facility_management.dto.response.handover.WarehouseHandoverEligibilityResponse;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest.HandoverStatus;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.AssetHandoverRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowOverdueServiceImpl implements BorrowOverdueService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository detailRepository;
    private final AssetHandoverRepository handoverRepository;
    private final EquipmentSkuRepository equipmentSkuRepository;
    private final UserRepository userRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowerIncidentService borrowerIncidentService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;
    private final EquipmentBorrowPenaltyService equipmentBorrowPenaltyService;

    // ─────────────────────────────────────────────────────────────────────────
    // Scheduler hooks
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public int markOverdueBorrows() {
        OffsetDateTime now = OffsetDateTime.now();
        List<BorrowRequest> overdue = borrowRequestRepository.findBorrowedPastReturnDeadline(now);

        if (overdue.isEmpty()) {
            return 0;
        }

        for (BorrowRequest request : overdue) {
            BorrowStatus previous = request.getStatus();
            request.setStatus(BorrowStatus.OVERDUE);
            request.setOverdueAt(now);
            borrowRequestHistoryService.record(request, BorrowRequestHistoryAction.MARKED_OVERDUE,
                    previous, BorrowStatus.OVERDUE, null,
                    "Scheduler đánh dấu quá hạn trả.");
        }

        borrowRequestRepository.saveAll(overdue);
        log.info("Marked {} borrow request(s) as OVERDUE", overdue.size());

        for (BorrowRequest request : overdue) {
            try {
                borrowNotificationService.onBorrowOverdue(request);
            } catch (Exception e) {
                log.error("Failed to notify overdue for request {}: {}", request.getId(), e.getMessage());
            }
            try {
                borrowerIncidentService.recordOverdue(request);
            } catch (Exception e) {
                log.error("Failed to record OVERDUE incident for request {}: {}", request.getId(), e.getMessage());
            }
            try {
                equipmentBorrowPenaltyService.applyOverduePenalty(
                        request.getRequesterId(), request.getId());
            } catch (Exception e) {
                log.error("Failed to apply OVERDUE penalty for request {}: {}",
                        request.getId(), e.getMessage());
            }
        }

        return overdue.size();
    }

    @Override
    @Transactional(readOnly = true)
    public int remindApproachingDeadline() {
        Duration reminderBefore = borrowTiming.getOverdue().getReminderBefore();
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime reminderUpper = now.plus(reminderBefore);

        List<BorrowRequest> approaching = borrowRequestRepository
                .findBorrowedNeedingReturnReminder(now, reminderUpper);

        if (approaching.isEmpty()) {
            return 0;
        }

        for (BorrowRequest request : approaching) {
            try {
                Duration timeLeft = Duration.between(now, request.getExpectedReturnDate());
                borrowNotificationService.remindUserReturnDeadline(request, timeLeft);
            } catch (Exception e) {
                log.error("Failed to send return reminder for request {}: {}", request.getId(), e.getMessage());
            }
        }

        log.info("Sent return deadline reminder for {} request(s)", approaching.size());
        return approaching.size();
    }

    private static final Set<Integer> ALLOWED_DUE_SOON_HOURS = Set.of(24, 48, 168);

    @Override
    @Transactional(readOnly = true)
    public List<DueSoonBorrowResponse> getDueSoonBorrows(Duration within) {
        Duration window = resolveDueSoonWindow(within);
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime upper = now.plus(window);

        return borrowRequestRepository.findBorrowedNeedingReturnReminder(now, upper).stream()
                .map(r -> toDueSoonResponse(r, now))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countDueSoonBorrows(Duration within) {
        Duration window = resolveDueSoonWindow(within);
        OffsetDateTime now = OffsetDateTime.now();
        return borrowRequestRepository.countBorrowedNeedingReturnReminder(now, now.plus(window));
    }

    private Duration resolveDueSoonWindow(Duration within) {
        if (within == null) {
            return Duration.ofHours(24);
        }
        long hours = within.toHours();
        if (!ALLOWED_DUE_SOON_HOURS.contains((int) hours) || within.minusHours(hours).abs().toMinutes() > 0) {
            throw new BadRequestException(
                    "withinHours chỉ hỗ trợ 24, 48 hoặc 168 (7 ngày).");
        }
        return within;
    }

    private DueSoonBorrowResponse toDueSoonResponse(BorrowRequest request, OffsetDateTime now) {
        User borrower = userRepository.findById(request.getRequesterId()).orElse(null);
        long minutesUntilReturn = ChronoUnit.MINUTES.between(now, request.getExpectedReturnDate());
        int confirmedLines = (int) request.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .count();

        return DueSoonBorrowResponse.builder()
                .borrowRequestId(request.getId())
                .eventPurpose(request.getEventPurpose())
                .eventLocation(request.getEventLocation())
                .expectedBorrowDate(request.getExpectedBorrowDate())
                .expectedReturnDate(request.getExpectedReturnDate())
                .minutesUntilReturn(Math.max(1, minutesUntilReturn))
                .borrowerName(borrower != null ? borrower.getFullName() : null)
                .borrowerEmail(borrower != null ? borrower.getEmail() : null)
                .borrowerPhoneNumber(borrower != null ? borrower.getPhoneNumber() : null)
                .borrowerUserId(request.getRequesterId())
                .confirmedLineCount(confirmedLines)
                .equipmentSummary(confirmedLines + " thiết bị")
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin UI
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<OverdueBorrowResponse> getOverdueBorrows() {
        List<BorrowRequest> overdueRequests = borrowRequestRepository.findAllOverdue();
        List<OverdueBorrowResponse> result = new ArrayList<>();

        for (BorrowRequest request : overdueRequests) {
            result.add(toOverdueResponse(request));
        }

        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public OverdueBorrowResponse getOverdueBorrowById(UUID borrowRequestId) {
        BorrowRequest request = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));
        if (request.getStatus() != BorrowStatus.OVERDUE) {
            throw new BadRequestException("Đơn mượn không ở trạng thái OVERDUE.");
        }
        return toOverdueResponse(request);
    }

    @Override
    @Transactional(readOnly = true)
    public NextAffectedBorrowResponse findNextAffectedBorrow(UUID borrowRequestId, UUID detailId) {
        BorrowRequest overdueBorrow = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));

        if (overdueBorrow.getStatus() != BorrowStatus.OVERDUE) {
            throw new BadRequestException("Đơn mượn không ở trạng thái OVERDUE.");
        }

        BorrowRequestDetail detail = findDetail(overdueBorrow, detailId);
        return resolveNextAffected(overdueBorrow, detail);
    }

    @Override
    @Transactional(readOnly = true)
    public OverdueBorrowResponse getOverdueAnalysisForOwner(UUID borrowRequestId, UUID requesterId) {
        BorrowRequest request = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + borrowRequestId));

        if (!request.getRequesterId().equals(requesterId)) {
            throw new BadRequestException("Bạn không có quyền xem phân tích quá hạn của đơn này.");
        }
        if (request.getStatus() != BorrowStatus.OVERDUE) {
            throw new BadRequestException("Đơn mượn không ở trạng thái OVERDUE.");
        }

        return toOverdueResponse(request);
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseHandoverEligibilityResponse getWarehouseHandoverEligibility(UUID approvedBorrowId) {
        BorrowRequest approvedBorrow = borrowRequestRepository.findById(approvedBorrowId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + approvedBorrowId));

        if (approvedBorrow.getStatus() != BorrowStatus.APPROVED) {
            throw new BadRequestException("Chỉ kiểm tra bàn giao kho cho đơn APPROVED.");
        }

        List<WarehouseHandoverEligibilityResponse.LineEligibility> lines = new ArrayList<>();
        String blockReason = null;
        boolean canConfirm = true;

        for (BorrowRequestDetail detail : approvedBorrow.getDetails()) {
            if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
                continue;
            }
            if (detail.isHandoverConfirmedByAdmin()) {
                lines.add(WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                        .detailId(detail.getId())
                        .equipmentName(detail.getEquipment().getName())
                        .canConfirmFromWarehouse(true)
                        .unmetQuantity(0)
                        .warehouseAvailableQuantity(physicalWarehouseAvailable(detail))
                        .build());
                continue;
            }
            WarehouseHandoverEligibilityResponse.LineEligibility lineEligibility =
                    evaluateWarehouseLine(approvedBorrow, detail);
            lines.add(lineEligibility);
            if (!lineEligibility.isCanConfirmFromWarehouse()) {
                canConfirm = false;
                if (blockReason == null) {
                    blockReason = lineEligibility.getReason();
                }
            }
        }

        return WarehouseHandoverEligibilityResponse.builder()
                .borrowRequestId(approvedBorrowId)
                .canConfirmFromWarehouse(canConfirm)
                .blockReason(blockReason)
                .lines(lines)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public void validateWarehouseHandover(UUID approvedBorrowId) {
        WarehouseHandoverEligibilityResponse eligibility = getWarehouseHandoverEligibility(approvedBorrowId);
        if (!eligibility.isCanConfirmFromWarehouse()) {
            throw new BadRequestException(eligibility.getBlockReason() != null
                    ? eligibility.getBlockReason()
                    : "Không thể bàn giao từ kho. Cần chờ bàn giao từ đơn quá hạn.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void validateAssetHandoverCreate(UUID overdueBorrowId, UUID fromDetailId) {
        BorrowRequest overdueBorrow = borrowRequestRepository.findById(overdueBorrowId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + overdueBorrowId));
        BorrowRequestDetail fromDetail = findDetail(overdueBorrow, fromDetailId);

        NextAffectedBorrowResponse nextAffected = resolveNextAffected(overdueBorrow, fromDetail);
        Optional<AssetHandoverRequest> pendingHandover = handoverRepository
                .findPendingByFromBorrowAndEquipment(overdueBorrowId, fromDetail.getEquipment().getId());

        TransferAvailability avail = checkTransferAvailability(
                overdueBorrow, fromDetail, nextAffected, pendingHandover);
        if (!avail.isAvailable()) {
            throw new BadRequestException(avail.reason());
        }
    }

    private WarehouseHandoverEligibilityResponse.LineEligibility evaluateWarehouseLine(
            BorrowRequest approvedBorrow, BorrowRequestDetail bDetail) {
        WarehouseHandoverEligibilityResponse.LineEligibility line =
                evaluateWarehouseLineUnchecked(approvedBorrow, bDetail);
        return enrichWithBlockingHolder(approvedBorrow, bDetail, line);
    }

    private WarehouseHandoverEligibilityResponse.LineEligibility evaluateWarehouseLineUnchecked(
            BorrowRequest approvedBorrow, BorrowRequestDetail bDetail) {
        UUID equipmentId = bDetail.getEquipment().getId();
        List<BorrowRequestDetail> heldDetails =
                detailRepository.findHeldOutstandingDetailsByEquipment(equipmentId);

        for (BorrowRequestDetail aDetail : heldDetails) {
            BorrowRequest holder = aDetail.getBorrowRequest();
            List<BorrowRequestDetail> nextLines = detailRepository.findNextAffectedApprovedLines(
                    equipmentId,
                    holder.getId(),
                    bufferEnd(holder));
            if (nextLines.isEmpty()) {
                continue;
            }

            BorrowRequestDetail firstNext = nextLines.get(0);
            if (!firstNext.getBorrowRequest().getId().equals(approvedBorrow.getId())) {
                continue;
            }
            if (!firstNext.getId().equals(bDetail.getId())) {
                continue;
            }

            int unmet = computeUnmetQuantity(firstNext);
            int available = physicalWarehouseAvailable(bDetail);
            User holderUser = userRepository.findById(holder.getRequesterId()).orElse(null);
            String holderName = holderUser != null ? holderUser.getFullName() : "Giảng viên";
            String holderEmail = holderUser != null ? holderUser.getEmail() : "";
            String holderPhone = holderUser != null ? holderUser.getPhoneNumber() : null;

            if (unmet <= 0) {
                return lineEligibilityBuilder(bDetail, true, available, unmet, holder, holderName, holderEmail, holderPhone, null);
            }

            if (holder.getStatus() == BorrowStatus.RETURNING) {
                String reason = "Đơn \"" + holder.getEventPurpose()
                        + "\" đang chờ confirm trả. Kho không thể bàn giao cho đơn này cho đến khi admin xác nhận trả.";
                return lineEligibilityBuilder(bDetail, false, available, unmet, holder, holderName, holderEmail, holderPhone, reason);
            }

            if (available >= unmet) {
                return lineEligibilityBuilder(bDetail, true, available, unmet, holder, holderName, holderEmail, holderPhone, null);
            }

            String reason = warehouseShortageWithContactA(holderName, holderEmail, holderPhone);
            return lineEligibilityBuilder(bDetail, false, available, unmet, holder, holderName, holderEmail, holderPhone, reason);
        }

        int unmet = computeUnmetQuantity(bDetail);
        int available = physicalWarehouseAvailable(bDetail);
        if (unmet <= 0 || available >= unmet) {
            return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                    .detailId(bDetail.getId())
                    .equipmentName(bDetail.getEquipment().getName())
                    .canConfirmFromWarehouse(true)
                    .unmetQuantity(unmet)
                    .warehouseAvailableQuantity(available)
                    .build();
        }

        Optional<BlockingHolderContext> blocking = findBlockingHolderForApprovedLine(approvedBorrow, bDetail);
        if (blocking.isPresent()) {
            BlockingHolderContext ctx = blocking.get();
            BorrowRequest holder = ctx.holder();
            User holderUser = ctx.user();
            String holderName = holderUser != null ? holderUser.getFullName() : "Giảng viên";
            String holderEmail = holderUser != null ? holderUser.getEmail() : "";
            String holderPhone = holderUser != null ? holderUser.getPhoneNumber() : null;
            String reason = warehouseShortageWithContactA(holderName, holderEmail, holderPhone);
            return lineEligibilityBuilder(
                    bDetail, false, available, unmet, holder, holderName, holderEmail, holderPhone, reason);
        }

        return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                .detailId(bDetail.getId())
                .equipmentName(bDetail.getEquipment().getName())
                .canConfirmFromWarehouse(false)
                .reason(warehouseShortageUrgentOnly())
                .unmetQuantity(unmet)
                .warehouseAvailableQuantity(available)
                .build();
    }

    private WarehouseHandoverEligibilityResponse.LineEligibility lineEligibilityBuilder(
            BorrowRequestDetail bDetail,
            boolean canConfirm,
            int available,
            int unmet,
            BorrowRequest holder,
            String holderName,
            String holderEmail,
            String holderPhone,
            String reason) {
        return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                .detailId(bDetail.getId())
                .equipmentName(bDetail.getEquipment().getName())
                .canConfirmFromWarehouse(canConfirm)
                .reason(reason)
                .blockingOverdueBorrowId(holder.getId())
                .blockingOverdueEventPurpose(holder.getEventPurpose())
                .blockingOverdueStatus(holder.getStatus().name())
                .blockingOverdueExpectedReturnDate(holder.getExpectedReturnDate())
                .blockingOverdueBorrowerName(holderName)
                .blockingOverdueBorrowerEmail(holderEmail)
                .blockingOverdueBorrowerPhoneNumber(holderPhone)
                .unmetQuantity(unmet)
                .warehouseAvailableQuantity(available)
                .build();
    }

    private Optional<BlockingHolderContext> findBlockingHolderForApprovedLine(
            BorrowRequest approvedBorrow, BorrowRequestDetail bDetail) {
        UUID equipmentId = bDetail.getEquipment().getId();
        for (BorrowRequestDetail aDetail : detailRepository.findHeldOutstandingDetailsByEquipment(equipmentId)) {
            BorrowRequest holder = aDetail.getBorrowRequest();
            List<BorrowRequestDetail> nextLines = detailRepository.findNextAffectedApprovedLines(
                    equipmentId,
                    holder.getId(),
                    bufferEnd(holder));
            boolean affectsThisBorrow = nextLines.stream().anyMatch(next ->
                    next.getBorrowRequest().getId().equals(approvedBorrow.getId())
                            && next.getId().equals(bDetail.getId()));
            if (affectsThisBorrow) {
                User holderUser = userRepository.findById(holder.getRequesterId()).orElse(null);
                return Optional.of(new BlockingHolderContext(holder, holderUser));
            }
        }
        return Optional.empty();
    }

    private record BlockingHolderContext(BorrowRequest holder, User user) {}

    private WarehouseHandoverEligibilityResponse.LineEligibility enrichWithBlockingHolder(
            BorrowRequest approvedBorrow,
            BorrowRequestDetail bDetail,
            WarehouseHandoverEligibilityResponse.LineEligibility line) {
        if (line.getBlockingOverdueBorrowId() != null) {
            return line;
        }
        return findBlockingHolderForApprovedLine(approvedBorrow, bDetail)
                .map(ctx -> attachBlockingHolder(line, ctx))
                .orElse(line);
    }

    private WarehouseHandoverEligibilityResponse.LineEligibility attachBlockingHolder(
            WarehouseHandoverEligibilityResponse.LineEligibility line,
            BlockingHolderContext ctx) {
        BorrowRequest holder = ctx.holder();
        User holderUser = ctx.user();
        String holderName = holderUser != null ? holderUser.getFullName() : "Giảng viên";
        String holderEmail = holderUser != null ? holderUser.getEmail() : "";
        String holderPhone = holderUser != null ? holderUser.getPhoneNumber() : null;
        return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                .detailId(line.getDetailId())
                .equipmentName(line.getEquipmentName())
                .canConfirmFromWarehouse(line.isCanConfirmFromWarehouse())
                .reason(line.getReason())
                .blockingOverdueBorrowId(holder.getId())
                .blockingOverdueEventPurpose(holder.getEventPurpose())
                .blockingOverdueStatus(holder.getStatus().name())
                .blockingOverdueExpectedReturnDate(holder.getExpectedReturnDate())
                .blockingOverdueBorrowerName(holderName)
                .blockingOverdueBorrowerEmail(holderEmail)
                .blockingOverdueBorrowerPhoneNumber(holderPhone)
                .remainingInWindow(line.getRemainingInWindow())
                .unmetQuantity(line.getUnmetQuantity())
                .warehouseAvailableQuantity(line.getWarehouseAvailableQuantity())
                .build();
    }

    private int physicalWarehouseAvailable(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            return (int) equipmentSkuRepository.countByEquipmentIdAndStatus(
                    equipment.getId(), SkuStatus.AVAILABLE);
        }
        return Math.max(0, equipment.getAvailableQuantity());
    }

    private static String warehouseShortageWithContactA(String fullName, String email, String phone) {
        StringBuilder sb = new StringBuilder("Kho không đủ tại thời điểm nhận — liên hệ A: ")
                .append(fullName).append(" (").append(email);
        if (phone != null && !phone.isBlank()) {
            sb.append(", ").append(phone.trim());
        }
        sb.append(") hoặc tạo đơn khẩn cấp.");
        return sb.toString();
    }

    private static String warehouseShortageUrgentOnly() {
        return "Kho không đủ tại thời điểm nhận — tạo đơn khẩn cấp.";
    }

    /**
     * True when B already physically holds units from an accepted A→B transfer.
     * Pre-handover {@code outstanding == requested} is only a commitment, so warehouse
     * stays blocked until A→B delivers. After a partial transfer, leftover on A is
     * independent of B's remaining warehouse shortage.
     */
    private boolean alreadyReceivedFromAssetHandover(BorrowRequestDetail bDetail) {
        if (bDetail.getEquipment().getManagementType() == ManagementType.BY_SERIAL) {
            return inventoryHelper.countPhysicallyHeldSkus(bDetail) > 0;
        }
        int outstanding = bDetail.getOutstandingQuantity();
        int requested = bDetail.getRequestedQuantity();
        return !bDetail.isHandoverConfirmedByAdmin() && outstanding > 0 && outstanding < requested;
    }

    private int computeUnmetQuantity(BorrowRequestDetail nextDetail) {
        if (nextDetail.isHandoverConfirmedByAdmin()) {
            return 0;
        }
        int required = nextDetail.getRequestedQuantity();
        int fulfilledQty = 0;
        if (nextDetail.getEquipment().getManagementType() == ManagementType.BY_SERIAL) {
            long reservedCount = nextDetail.getAssignedSkus() == null ? 0
                    : nextDetail.getAssignedSkus().stream()
                    .filter(ds -> ds.getEquipmentSku() != null
                            && ds.getEquipmentSku().getStatus() == SkuStatus.RESERVED)
                    .count();
            fulfilledQty = (int) reservedCount + inventoryHelper.countPhysicallyHeldSkus(nextDetail);
        } else {
            int outstanding = nextDetail.getOutstandingQuantity();
            if (outstanding > 0 && outstanding < required) {
                fulfilledQty = outstanding;
            }
        }
        return Math.max(0, required - fulfilledQty);
    }

    private OverdueBorrowResponse toOverdueResponse(BorrowRequest request) {
        User borrower = userRepository.findById(request.getRequesterId()).orElse(null);
        long overdueMinutes = request.getOverdueAt() != null
                ? ChronoUnit.MINUTES.between(request.getOverdueAt(), OffsetDateTime.now())
                : 0;

        List<OverdueEquipmentLine> lines = new ArrayList<>();
        for (BorrowRequestDetail detail : request.getDetails()) {
            if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) continue;
            lines.add(buildEquipmentLine(request, detail));
        }

        return OverdueBorrowResponse.builder()
                .borrowRequestId(request.getId())
                .eventPurpose(request.getEventPurpose())
                .eventLocation(request.getEventLocation())
                .expectedReturnDate(request.getExpectedReturnDate())
                .overdueAt(request.getOverdueAt())
                .overdueMinutes(overdueMinutes)
                .borrowerName(borrower != null ? borrower.getFullName() : null)
                .borrowerEmail(borrower != null ? borrower.getEmail() : null)
                .borrowerPhoneNumber(borrower != null ? borrower.getPhoneNumber() : null)
                .borrowerUserId(request.getRequesterId())
                .equipmentLines(lines)
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Internal helpers
    // ─────────────────────────────────────────────────────────────────────────

    private OverdueEquipmentLine buildEquipmentLine(BorrowRequest request, BorrowRequestDetail detail) {
        NextAffectedBorrowResponse nextAffected = resolveNextAffected(request, detail);
        Optional<AssetHandoverRequest> pendingHandover = handoverRepository
                .findPendingByFromBorrowAndEquipment(request.getId(), detail.getEquipment().getId());

        TransferAvailability avail = checkTransferAvailability(request, detail, nextAffected, pendingHandover);

        AssetHandoverResponse pendingHandoverResponse = pendingHandover
                .map(this::toHandoverResponse)
                .orElse(null);

        return OverdueEquipmentLine.builder()
                .detailId(detail.getId())
                .equipmentId(detail.getEquipment().getId())
                .equipmentName(detail.getEquipment().getName())
                .managementType(detail.getEquipment().getManagementType().name())
                .requestedQuantity(detail.getRequestedQuantity())
                .nextAffectedBorrow(nextAffected)
                .transferAvailable(avail.isAvailable())
                .transferUnavailableReason(avail.reason())
                .pendingHandover(pendingHandoverResponse)
                .build();
    }

    /**
     * Kiểm tra tất cả 9 điều kiện để hiện nút Transfer Asset.
     */
    private TransferAvailability checkTransferAvailability(BorrowRequest request,
                                                            BorrowRequestDetail detail,
                                                            NextAffectedBorrowResponse nextAffected,
                                                            Optional<AssetHandoverRequest> pendingHandover) {
        // C1: đơn phải OVERDUE
        if (request.getStatus() != BorrowStatus.OVERDUE) {
            return TransferAvailability.blocked("Đơn không ở trạng thái OVERDUE.");
        }
        // C4: không có handover PENDING
        if (pendingHandover.isPresent()) {
            return TransferAvailability.blocked("Đã tồn tại yêu cầu bàn giao đang chờ xử lý.");
        }
        // C5: đơn chưa được giải quyết
        if (detail.isReturnConfirmedByAdmin()) {
            return TransferAvailability.blocked("Dòng thiết bị đã được xác nhận trả.");
        }
        // C2: có đơn APPROVED tiếp theo bị ảnh hưởng
        if (nextAffected == null) {
            return TransferAvailability.blocked("Không có đơn mượn nào bị ảnh hưởng bởi đơn này.");
        }
        // C7: B chưa được phân bổ thiết bị khác cho đơn này
        if (nextAffected.getUnmetQuantity() != null && nextAffected.getUnmetQuantity() <= 0) {
            return TransferAvailability.blocked("Người mượn tiếp theo đã đủ thiết bị.");
        }
        // C6: thiết bị vẫn transferable
        if (!hasTransferableUnits(detail)) {
            return TransferAvailability.blocked("Thiết bị không còn ở trạng thái có thể bàn giao (đang sửa/mất/hỏng).");
        }
        // C8+C9: số lượng/SKU check thực hiện khi tạo handover — ở đây chỉ kiểm tra cơ bản
        return TransferAvailability.ok();
    }

    private boolean hasTransferableUnits(BorrowRequestDetail detail) {
        if (detail.getEquipment().getManagementType() == ManagementType.BY_SERIAL) {
            return detail.getAssignedSkus().stream()
                    .anyMatch(ds -> ds.getEquipmentSku().getStatus() == SkuStatus.BORROWED);
        }
        // BY_QUANTITY: nếu detail vẫn còn confirmed và không bị disapproved
        return detail.isConfirmedByAdmin() && !detail.isDisapprovedByAdmin();
    }

    private NextAffectedBorrowResponse resolveNextAffected(BorrowRequest overdueRequest,
                                                             BorrowRequestDetail detail) {
        List<BorrowRequestDetail> candidates = detailRepository.findNextAffectedApprovedLines(
                detail.getEquipment().getId(),
                overdueRequest.getId(),
                bufferEnd(overdueRequest)
        );

        if (candidates.isEmpty()) return null;

        // Lấy đơn gần nhất (đã sort theo expectedBorrowDate ASC)
        BorrowRequestDetail nextDetail = candidates.get(0);
        BorrowRequest nextBorrow = nextDetail.getBorrowRequest();
        User nextBorrower = userRepository.findById(nextBorrow.getRequesterId()).orElse(null);

        int required = nextDetail.getRequestedQuantity();
        int fulfilledQty = required - computeUnmetQuantity(nextDetail);
        int unmet = computeUnmetQuantity(nextDetail);

        return NextAffectedBorrowResponse.builder()
                .borrowRequestId(nextBorrow.getId())
                .detailId(nextDetail.getId())
                .eventPurpose(nextBorrow.getEventPurpose())
                .eventLocation(nextBorrow.getEventLocation())
                .expectedBorrowDate(nextBorrow.getExpectedBorrowDate())
                .expectedReturnDate(nextBorrow.getExpectedReturnDate())
                .borrowerName(nextBorrower != null ? nextBorrower.getFullName() : null)
                .borrowerEmail(nextBorrower != null ? nextBorrower.getEmail() : null)
                .borrowerPhoneNumber(nextBorrower != null ? nextBorrower.getPhoneNumber() : null)
                .requiredQuantity(required)
                .fulfilledQuantity(fulfilledQty)
                .unmetQuantity(unmet)
                .build();
    }

    private BorrowRequestDetail findDetail(BorrowRequest request, UUID detailId) {
        return request.getDetails().stream()
                .filter(d -> d.getId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Detail not found: " + detailId));
    }

    AssetHandoverResponse toHandoverResponse(AssetHandoverRequest h) {
        User fromBorrower = userRepository.findById(h.getFromBorrow().getRequesterId()).orElse(null);
        User toBorrower = userRepository.findById(h.getToBorrow().getRequesterId()).orElse(null);

        List<HandoverSkuResponse> skus = h.getSkus().stream()
                .map(s -> HandoverSkuResponse.builder()
                        .skuId(s.getSku().getId())
                        .skuCode(s.getSkuCode())
                        .condition(s.getCondition())
                        .acceptedCondition(s.getAcceptedCondition())
                        .build())
                .toList();

        return AssetHandoverResponse.builder()
                .id(h.getId())
                .fromBorrowId(h.getFromBorrow().getId())
                .fromBorrowerName(fromBorrower != null ? fromBorrower.getFullName() : null)
                .fromBorrowerEmail(fromBorrower != null ? fromBorrower.getEmail() : null)
                .toBorrowId(h.getToBorrow().getId())
                .toBorrowerName(toBorrower != null ? toBorrower.getFullName() : null)
                .toBorrowerEmail(toBorrower != null ? toBorrower.getEmail() : null)
                .toEventPurpose(h.getToBorrow().getEventPurpose())
                .toExpectedBorrowDate(h.getToBorrow().getExpectedBorrowDate())
                .equipmentId(h.getEquipment().getId())
                .equipmentName(h.getEquipment().getName())
                .managementType(h.getManagementType())
                .transferQuantity(h.getTransferQuantity())
                .skus(skus)
                .goodQuantity(h.getGoodQuantity())
                .damagedQuantity(h.getDamagedQuantity())
                .lostQuantity(h.getLostQuantity())
                .acceptedGoodQuantity(h.getAcceptedGoodQuantity())
                .acceptedDamagedQuantity(h.getAcceptedDamagedQuantity())
                .acceptedLostQuantity(h.getAcceptedLostQuantity())
                .status(h.getStatus())
                .rejectReason(h.getRejectReason())
                .borrowerNote(h.getBorrowerNote())
                .decidedAt(h.getDecidedAt())
                .createdAt(h.getCreatedAt())
                .updatedAt(h.getUpdatedAt())
                .damagedAwaitingAdminConfirm(damagedAwaitingAdminConfirm(h))
                .build();
    }

    private boolean damagedAwaitingAdminConfirm(AssetHandoverRequest h) {
        if (h.getStatus() != HandoverStatus.ACCEPTED) {
            return false;
        }
        if (h.getManagementType() == ManagementType.BY_SERIAL) {
            return h.getSkus().stream().anyMatch(s ->
                    s.getAcceptedCondition() == ItemCondition.DAMAGED
                            && s.getSku() != null
                            && s.getSku().getStatus() == SkuStatus.BORROWED);
        }
        int accepted = h.getAcceptedDamagedQuantity() != null ? h.getAcceptedDamagedQuantity() : 0;
        if (accepted <= 0 || h.getFromDetail() == null || h.getFromDetail().getQuantityBreakdown() == null) {
            return false;
        }
        return h.getFromDetail().getQuantityBreakdown().stream()
                .anyMatch(b -> b.isPending() && b.getCondition() == ItemCondition.DAMAGED);
    }

    private OffsetDateTime bufferEnd(BorrowRequest request) {
        return BorrowTimeWindowUtil.plusBuffer(
                request.getExpectedReturnDate(), borrowTiming.getTurnover().getBufferTime());
    }

    private record TransferAvailability(boolean isAvailable, String reason) {
        static TransferAvailability ok() { return new TransferAvailability(true, null); }
        static TransferAvailability blocked(String reason) { return new TransferAvailability(false, reason); }
    }
}
