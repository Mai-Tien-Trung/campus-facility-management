package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.dto.response.handover.AssetHandoverResponse;
import com.capstone.campus_facility_management.dto.response.handover.HandoverSkuResponse;
import com.capstone.campus_facility_management.dto.response.handover.NextAffectedBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse.OverdueEquipmentLine;
import com.capstone.campus_facility_management.dto.response.handover.WarehouseHandoverEligibilityResponse;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.AssetHandoverRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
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
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowOverdueServiceImpl implements BorrowOverdueService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository detailRepository;
    private final AssetHandoverRepository handoverRepository;
    private final UserRepository userRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowerIncidentService borrowerIncidentService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;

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
        // Warehouse handover now always proceeds — shortage is handled by replace + auto-cut.
        // blockReason is repurposed as a warning shown to the admin (does NOT disable the button).
        String shortageWarning = null;

        for (BorrowRequestDetail detail : approvedBorrow.getDetails()) {
            if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
                continue;
            }
            // Already handed over (A→B or prior warehouse confirm) — skip eligibility check
            if (detail.isHandoverConfirmedByAdmin()) {
                lines.add(WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                        .detailId(detail.getId())
                        .equipmentName(detail.getEquipment().getName())
                        .canConfirmFromWarehouse(true)
                        .unmetQuantity(0)
                        .build());
                continue;
            }
            WarehouseHandoverEligibilityResponse.LineEligibility lineEligibility =
                    evaluateWarehouseLine(approvedBorrow, detail);
            // Always allow confirm — auto-cut covers shortage at handover time
            WarehouseHandoverEligibilityResponse.LineEligibility adjusted =
                    WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                            .detailId(lineEligibility.getDetailId())
                            .equipmentName(lineEligibility.getEquipmentName())
                            .canConfirmFromWarehouse(true)           // always allowed
                            .reason(lineEligibility.getReason())     // kept as info
                            .blockingOverdueBorrowId(lineEligibility.getBlockingOverdueBorrowId())
                            .blockingOverdueEventPurpose(lineEligibility.getBlockingOverdueEventPurpose())
                            .remainingInWindow(lineEligibility.getRemainingInWindow())
                            .unmetQuantity(lineEligibility.getUnmetQuantity())
                            .build();
            lines.add(adjusted);
            if (lineEligibility.getUnmetQuantity() != null && lineEligibility.getUnmetQuantity() > 0
                    && shortageWarning == null) {
                shortageWarning = "Kho không đủ " + lineEligibility.getUnmetQuantity()
                        + " " + lineEligibility.getEquipmentName()
                        + " — số lượng sẽ được tự động cắt giảm khi xác nhận bàn giao.";
            }
        }

        return WarehouseHandoverEligibilityResponse.builder()
                .borrowRequestId(approvedBorrowId)
                .canConfirmFromWarehouse(true)     // always true — auto-cut handles shortage
                .blockReason(shortageWarning)      // repurposed: warning only, not a block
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
    public void validateWarehouseHandoverDetail(UUID approvedBorrowId, UUID detailId) {
        WarehouseHandoverEligibilityResponse eligibility = getWarehouseHandoverEligibility(approvedBorrowId);
        WarehouseHandoverEligibilityResponse.LineEligibility line = eligibility.getLines().stream()
                .filter(item -> item.getDetailId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Detail not found: " + detailId));

        if (!line.isCanConfirmFromWarehouse()) {
            throw new BadRequestException(line.getReason() != null
                    ? line.getReason()
                    : "Không thể bàn giao dòng thiết bị này từ kho. Cần chờ bàn giao từ đơn quá hạn.");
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
        UUID equipmentId = bDetail.getEquipment().getId();
        List<BorrowRequestDetail> overdueDetails =
                detailRepository.findOverdueConfirmedDetailsByEquipment(equipmentId);

        for (BorrowRequestDetail aDetail : overdueDetails) {
            BorrowRequest overdueA = aDetail.getBorrowRequest();
            List<BorrowRequestDetail> nextLines = detailRepository.findNextAffectedApprovedLines(
                    equipmentId,
                    overdueA.getId(),
                    overdueA.getExpectedBorrowDate(),
                    overdueA.getExpectedReturnDate());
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
            if (unmet <= 0) {
                return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                        .detailId(bDetail.getId())
                        .equipmentName(bDetail.getEquipment().getName())
                        .canConfirmFromWarehouse(true)
                        .unmetQuantity(unmet)
                        .build();
            }

            // A vẫn đang giữ thiết bị (chưa trả kho) → B không thể nhận từ kho
            String reason = "Người mượn quá hạn \"" + overdueA.getEventPurpose()
                    + "\" vẫn đang giữ thiết bị (chưa trả về kho). "
                    + "Cần bàn giao trực tiếp A→B hoặc chờ A trả xong.";
            return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                    .detailId(bDetail.getId())
                    .equipmentName(bDetail.getEquipment().getName())
                    .canConfirmFromWarehouse(false)
                    .reason(reason)
                    .blockingOverdueBorrowId(overdueA.getId())
                    .blockingOverdueEventPurpose(overdueA.getEventPurpose())
                    .unmetQuantity(unmet)
                    .build();
        }

        return WarehouseHandoverEligibilityResponse.LineEligibility.builder()
                .detailId(bDetail.getId())
                .equipmentName(bDetail.getEquipment().getName())
                .canConfirmFromWarehouse(true)
                .build();
    }

    private int computeUnmetQuantity(BorrowRequestDetail nextDetail) {
        if (nextDetail.isHandoverConfirmedByAdmin()) {
            return 0;
        }
        int fulfilledQty = 0;
        if (nextDetail.getEquipment().getManagementType() == ManagementType.BY_SERIAL) {
            // Only count RESERVED SKUs (physically in warehouse, confirmed for B's window).
            // BORROWED SKUs in B's assignedSkus are time-slot reservations still held by A —
            // they are NOT yet physically with B and must not be counted as fulfilled.
            // After A→B handover is accepted, handoverConfirmedByAdmin=true so the early return above fires.
            long reservedCount = nextDetail.getAssignedSkus().stream()
                    .filter(ds -> ds.getEquipmentSku().getStatus() == SkuStatus.RESERVED)
                    .count();
            fulfilledQty = (int) reservedCount;
        }
        int required = nextDetail.getRequestedQuantity();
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
            return TransferAvailability.blocked("Không có đơn APPROVED nào bị ảnh hưởng bởi đơn này.");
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
                overdueRequest.getExpectedBorrowDate(),
                overdueRequest.getExpectedReturnDate()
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
                .build();
    }

    private record TransferAvailability(boolean isAvailable, String reason) {
        static TransferAvailability ok() { return new TransferAvailability(true, null); }
        static TransferAvailability blocked(String reason) { return new TransferAvailability(false, reason); }
    }
}
