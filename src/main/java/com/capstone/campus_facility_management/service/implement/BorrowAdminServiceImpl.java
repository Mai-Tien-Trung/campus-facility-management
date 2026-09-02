package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowConfirmDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ResolveShortageDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ConfirmHandoverRequest;
import com.capstone.campus_facility_management.dto.request.borrow.DeductBorrowDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.UrgentBorrowRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowRequestLine;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.AdminBorrowDateOption;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowDetailResponse;
import com.capstone.campus_facility_management.dto.response.borrow.AvailableSkuResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ResolveShortageResponse;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.mapper.BorrowRequestMapper;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.projection.BorrowDateCountRow;
import com.capstone.campus_facility_management.service.AssetHandoverService;
import com.capstone.campus_facility_management.service.BorrowAdminService;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowAdminServiceImpl implements BorrowAdminService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final List<BorrowStatus> ADMIN_ACTIVE_STATUSES = List.of(
            BorrowStatus.PENDING,
            BorrowStatus.APPROVED,
            BorrowStatus.BORROWED,
            BorrowStatus.RETURNING
    );

    private static final List<BorrowStatus> ADMIN_HISTORY_STATUSES = List.of(
            BorrowStatus.NOT_COLLECTED,
            BorrowStatus.RETURNED,
            BorrowStatus.REJECTED
    );

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final UserRepository userRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final BorrowRequestMapper borrowRequestMapper;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;
    private final BorrowOverdueService borrowOverdueService;
    private final BorrowerIncidentService borrowerIncidentService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;
    private final EquipmentBorrowPenaltyService equipmentBorrowPenaltyService;
    private final UserBlacklistService blacklistService;
    private final EquipmentSkuLogService skuLogService;
    private final AssetHandoverService assetHandoverService;

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — lấy tất cả đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getAllBorrowRequests(
            BorrowStatus status, String keyword, LocalDate borrowDate, Pageable pageable) {
        String normalizedKeyword = normalizeAdminSearchKeyword(keyword);
        OffsetDateTime borrowFrom = toBorrowDayStart(borrowDate);
        OffsetDateTime borrowToExclusive = toBorrowDayEndExclusive(borrowDate);
        Page<BorrowRequest> page;

        if (status == null) {
            page = borrowDate == null
                    ? borrowRequestRepository.findAllForAdminByStatuses(
                            ADMIN_ACTIVE_STATUSES, normalizedKeyword, pageable)
                    : borrowRequestRepository.findAllForAdminByStatusesAndBorrowDate(
                            ADMIN_ACTIVE_STATUSES, normalizedKeyword, borrowFrom, borrowToExclusive, pageable);
        } else if (ADMIN_HISTORY_STATUSES.contains(status) || status == BorrowStatus.OVERDUE) {
            page = Page.empty(pageable);
        } else if (!ADMIN_ACTIVE_STATUSES.contains(status)) {
            page = Page.empty(pageable);
        } else {
            page = borrowDate == null
                    ? borrowRequestRepository.findAllForAdmin(status, normalizedKeyword, pageable)
                    : borrowRequestRepository.findAllForAdminAndBorrowDate(
                            status, normalizedKeyword, borrowFrom, borrowToExclusive, pageable);
        }

        Page<BorrowResponse> responsePage = mapToResponsePage(page);

        // Enrich isConflict flag on detail lines when fetching PENDING requests
        boolean includesPending = status == null || status == BorrowStatus.PENDING;
        if (includesPending) {
            enrichWithConflictFlags(responsePage.getContent());
        }
        return responsePage;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminBorrowDateOption> listActiveBorrowDates(BorrowStatus status, String keyword) {
        List<BorrowStatus> scope = resolveAdminActiveScope(status);
        if (scope.isEmpty()) {
            return List.of();
        }

        List<String> statusNames = scope.stream().map(Enum::name).toList();
        String normalizedKeyword = normalizeAdminSearchKeyword(keyword);

        return borrowRequestRepository.findAdminActiveBorrowDateCounts(statusNames, normalizedKeyword)
                .stream()
                .map(this::toBorrowDateOption)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getBorrowHistory(BorrowStatus status, String keyword, Pageable pageable) {
        List<BorrowStatus> statuses = resolveAdminHistoryStatuses(status);
        Page<BorrowRequest> page = borrowRequestRepository.findAdminHistory(
                statuses, normalizeAdminSearchKeyword(keyword), pageable);
        return mapToResponsePage(page);
    }

    @Override
    @Transactional(readOnly = true)
    public BorrowResponse getBorrowRequestById(UUID requestId) {
        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));
        BorrowResponse response = borrowRequestMapper.toResponse(borrowRequest);
        userRepository.findById(borrowRequest.getRequesterId()).ifPresent(user -> {
            response.setRequesterName(user.getFullName());
            response.setRequesterEmail(user.getEmail());
            response.setRequesterPhoneNumber(user.getPhoneNumber());
        });
        return response;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — tạo đơn mượn khẩn cấp (bỏ qua DRAFT/PENDING/APPROVED)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse createUrgentBorrowRequest(UrgentBorrowRequest request, UUID adminId) {
        OffsetDateTime expectedBorrow = request.getExpectedBorrowDate();
        OffsetDateTime expectedReturn = request.getExpectedReturnDate();

        LocalDate todayVn = LocalDate.now(VIETNAM_ZONE);
        if (!expectedBorrow.atZoneSameInstant(VIETNAM_ZONE).toLocalDate().equals(todayVn)) {
            throw new BadRequestException("Đơn khẩn cấp chỉ được tạo với ngày mượn trong ngày hôm nay.");
        }

        if (!expectedBorrow.isBefore(expectedReturn)) {
            throw new BadRequestException("Ngày trả phải sau ngày mượn.");
        }

        Duration minDuration = borrowTiming.getRequest().getMinBorrowDuration();
        if (expectedReturn.isBefore(expectedBorrow.plus(minDuration))) {
            String label = DurationDisplayUtil.formatVietnamese(minDuration);
            throw new BadRequestException(
                    "Thời gian trả phải cách thời gian mượn ít nhất " + label + ".");
        }

        User requester = userRepository.findById(request.getRequesterId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: " + request.getRequesterId()));

        if (!requester.isActive()) {
            throw new BadRequestException("Selected user account is inactive.");
        }

        if (!"user".equals(requester.getRole())) {
            throw new BadRequestException("Only lecturer accounts can be set as requester.");
        }

        blacklistService.checkNotBlacklisted(requester.getId(), "tạo và bàn giao đơn mượn khẩn cấp");

        BorrowRequest borrowRequest = BorrowRequest.builder()
                .requesterId(requester.getId())
                .status(BorrowStatus.BORROWED)
                .isUrgent(true)
                .eventPurpose(request.getEventPurpose())
                .eventLocation(request.getEventLocation().trim())
                .expectedBorrowDate(request.getExpectedBorrowDate())
                .expectedReturnDate(request.getExpectedReturnDate())
                .adminNote(request.getAdminNote() != null ? request.getAdminNote().trim() : null)
                .build();

        processUrgentBorrowItems(request, borrowRequest);

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Urgent borrow request created as BORROWED: id={}, requester={}, createdByAdmin={}, items={}",
                saved.getId(), requester.getId(), adminId, saved.getDetails().size());
        borrowRequestHistoryService.record(saved, BorrowRequestHistoryAction.URGENT_CREATED,
                null, BorrowStatus.BORROWED, adminId, "Admin tạo đơn mượn khẩn cấp.");

        BorrowResponse response = borrowRequestMapper.toResponse(saved);
        response.setRequesterName(requester.getFullName());
        response.setRequesterEmail(requester.getEmail());
        response.setRequesterPhoneNumber(requester.getPhoneNumber());
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableSkuResponse> getAvailableSkusForDeduct(UUID requestId, UUID detailId) {
        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));
        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);
        return inventoryHelper.getAvailableSkusForDeduct(detail);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — trừ kho thủ công trước khi duyệt (tuỳ chọn, đơn thường PENDING)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse deductBorrowDetail(UUID requestId, UUID detailId, DeductBorrowDetailRequest request) {
        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.isUrgent()) {
            throw new BadRequestException("Không thể trừ kho thủ công cho đơn mượn khẩn cấp.");
        }
        if (borrowRequest.getStatus() != BorrowStatus.PENDING) {
            throw new BadRequestException(
                    "Chỉ có thể trừ kho khi đơn ở trạng thái PENDING. Trạng thái hiện tại: "
                            + borrowRequest.getStatus());
        }

        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);

        if (detail.isInventoryDeducted()) {
            throw new BadRequestException("Dòng thiết bị này đã được trừ kho trước đó.");
        }
        if (detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
            throw new BadRequestException("Dòng thiết bị này đã có quyết định duyệt / từ chối.");
        }

        int remainingQty = inventoryHelper.deductDetailInventory(
                detail, request.getQuantity(), request.getSkuIds());

        detail.setInventoryDeducted(true);
        detail.setDeductedQuantity(request.getQuantity());
        borrowRequestDetailRepository.save(detail);

        log.info("Borrow line deducted: requestId={}, detailId={}, cut={}, remaining={}",
                requestId, detailId, request.getQuantity(), remainingQty);
        return borrowRequestMapper.toResponse(borrowRequest);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — xác nhận từng dòng thiết bị
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse confirmBorrowDetail(UUID requestId, UUID detailId,
                                              BorrowConfirmDetailRequest request) {

        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.getStatus() != BorrowStatus.PENDING) {
            throw new BadRequestException(
                    "Only PENDING requests can have items confirmed. Current status: "
                            + borrowRequest.getStatus());
        }

        blacklistService.checkNotBlacklisted(
                borrowRequest.getRequesterId(), "duyệt đơn mượn thiết bị");

        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);

        String pickupLocation = request.getPickupLocation() != null
                ? request.getPickupLocation().trim()
                : "";
        if (pickupLocation.isEmpty()) {
            throw new BadRequestException("Vui lòng nhập nơi lấy thiết bị.");
        }
        if (pickupLocation.length() > 200) {
            throw new BadRequestException("Nơi lấy thiết bị tối đa 200 ký tự.");
        }

        // Time-slot reservation: validate + assign SKUs by overlap window (not physical stock).
        inventoryHelper.reserveDetailInventoryOnConfirm(detail);

        detail.setPickupLocation(pickupLocation);
        detail.setConfirmedByAdmin(true);
        detail.setDisapprovedByAdmin(false);
        detail.setDisapproveNote(null);
        borrowRequestDetailRepository.save(detail);

        inventoryHelper.resolveRequestStatus(borrowRequest);

        return borrowRequestMapper.toResponse(borrowRequest);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> listPickupLocations() {
        return borrowRequestDetailRepository.findDistinctPickupLocations();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — từ chối từng dòng thiết bị
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse disapproveBorrowDetail(UUID requestId, UUID detailId,
                                                 BorrowDisapproveDetailRequest request) {

        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.getStatus() != BorrowStatus.PENDING) {
            throw new BadRequestException(
                    "Only PENDING requests can have items disapproved. Current status: "
                            + borrowRequest.getStatus());
        }

        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);

        if (detail.isConfirmedByAdmin()) {
            inventoryHelper.releaseDetailInventory(detail);
        }
        detail.setDisapprovedByAdmin(true);
        detail.setConfirmedByAdmin(false);
        detail.setDisapproveNote(request.getNote().trim());
        borrowRequestDetailRepository.save(detail);

        inventoryHelper.resolveRequestStatus(borrowRequest);

        return borrowRequestMapper.toResponse(borrowRequest);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — xác nhận bàn giao (APPROVED → BORROWED | NOT_COLLECTED)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse confirmHandover(UUID requestId, ConfirmHandoverRequest request) {

        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.getStatus() != BorrowStatus.APPROVED) {
            throw new BadRequestException(
                    "Chỉ có thể bàn giao khi đơn ở trạng thái APPROVED. "
                            + "Trạng thái hiện tại: " + borrowRequest.getStatus());
        }

        boolean collected = Boolean.TRUE.equals(request.getCollected());
        if (collected) {
            blacklistService.checkNotBlacklisted(
                    borrowRequest.getRequesterId(), "bàn giao thiết bị");
            borrowOverdueService.validateWarehouseHandover(requestId);
        }
        finalizeHandover(borrowRequest, collected, request.getAdminNote());

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Handover finalized: id={}, collected={}, status={}",
                requestId, request.getCollected(), saved.getStatus());
        borrowNotificationService.onHandoverFinalized(saved, collected);

        // Ghi nhận sự cố NOT_COLLECTED khi người mượn không đến nhận
        if (!collected) {
            try {
                borrowerIncidentService.recordNotCollected(saved, null);
            } catch (Exception e) {
                log.error("Failed to record NOT_COLLECTED incident for request {}: {}",
                        requestId, e.getMessage());
            }
            try {
                equipmentBorrowPenaltyService.applyNotCollectedPenalty(
                        saved.getRequesterId(), saved.getId());
            } catch (Exception e) {
                log.error("Failed to apply NOT_COLLECTED penalty for request {}: {}",
                        requestId, e.getMessage());
            }
        }

        return borrowRequestMapper.toResponse(saved);
    }
    @Override
    @Transactional
    public int expireApprovedNotCollected() {
        var gracePeriod = borrowTiming.getPickup().getGracePeriod();
        OffsetDateTime cutoff = OffsetDateTime.now().minus(gracePeriod);
        List<BorrowRequest> expired = borrowRequestRepository.findApprovedPastPickupDeadline(cutoff);
        String autoNote = "Auto: not collected within "
                + DurationDisplayUtil.formatVietnamese(gracePeriod) + " after expected borrow date.";

        List<BorrowRequest> updated = new java.util.ArrayList<>();
        for (BorrowRequest borrowRequest : expired) {
            if (borrowRequest.getStatus() != BorrowStatus.APPROVED) {
                continue;
            }
            // Skip if any line already handed over via A→B / partial warehouse confirm
            boolean anyHandedOver = borrowRequest.getDetails().stream()
                    .anyMatch(BorrowRequestDetail::isHandoverConfirmedByAdmin);
            if (anyHandedOver) {
                log.info("Skip auto NOT_COLLECTED for {} — partial handover already done",
                        borrowRequest.getId());
                continue;
            }
            finalizeHandover(borrowRequest, false, autoNote);
            updated.add(borrowRequest);
        }

        if (!updated.isEmpty()) {
            borrowRequestRepository.saveAll(updated);
            log.info("Auto NOT_COLLECTED: {} borrow request(s) past pickup deadline", updated.size());
            for (BorrowRequest borrowRequest : updated) {
                borrowNotificationService.onPickupAutoExpired(borrowRequest);
                try {
                    borrowerIncidentService.recordNotCollected(borrowRequest, null);
                } catch (Exception e) {
                    log.error("Failed to record NOT_COLLECTED incident for request {}: {}",
                            borrowRequest.getId(), e.getMessage());
                }
                try {
                    equipmentBorrowPenaltyService.applyNotCollectedPenalty(
                            borrowRequest.getRequesterId(), borrowRequest.getId());
                } catch (Exception e) {
                    log.error("Failed to apply NOT_COLLECTED penalty for request {}: {}",
                            borrowRequest.getId(), e.getMessage());
                }
            }
        }
        return updated.size();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — xác nhận trả từng dòng thiết bị
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse confirmReturnDetail(UUID requestId, UUID detailId,
                                              ConfirmReturnDetailRequest request,
                                              UUID adminId) {

        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.getStatus() != BorrowStatus.RETURNING) {
            throw new BadRequestException(
                    "Chỉ có thể xác nhận trả khi đơn ở trạng thái RETURNING. "
                            + "Trạng thái hiện tại: " + borrowRequest.getStatus());
        }

        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);

        if (!detail.isConfirmedByAdmin()) {
            throw new BadRequestException(
                    "Dòng thiết bị này không được duyệt trong đơn mượn, không thể xác nhận trả.");
        }

        if (detail.isReturnConfirmedByAdmin() && !inventoryHelper.hasPendingReturnBatch(detail)) {
            throw new BadRequestException("Dòng thiết bị này đã được xác nhận trả trước đó.");
        }

        detail.ensureOutstandingInitialized();

        if (!inventoryHelper.hasPendingReturnBatch(detail)) {
            throw new BadRequestException(
                    "Dòng này không có batch trả đang chờ xác nhận: "
                            + detail.getEquipment().getName());
        }

        Equipment equipment = detail.getEquipment();
        int returnedUnits;
        int outstanding = detail.effectiveOutstandingQuantity();

        int handoverDamaged = assetHandoverService.unfinalizedReportedDamagedQuantity(detail);
        if (handoverDamaged > 0) {
            assetHandoverService.finalizeReportedDamaged(detail, adminId);
            if (!inventoryHelper.hasPendingReturnBatch(detail)) {
                inventoryHelper.resolveStatusAfterReturnConfirm(borrowRequest);
                BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
                log.info("A→B DAMAGED confirmed: requestId={}, detailId={}, units={}, status={}",
                        requestId, detailId, handoverDamaged, saved.getStatus());
                if (saved.getStatus() == BorrowStatus.RETURNED) {
                    borrowNotificationService.onReturnCompleted(saved);
                }
                return borrowRequestMapper.toResponse(saved);
            }
        }

        if (equipment.getManagementType() == ManagementType.BY_QUANTITY) {
            int pendingQty = inventoryHelper.pendingReturnQuantity(detail);
            inventoryHelper.snapshotPendingLecturerBreakdownIfMissing(detail);
            if (request.getQuantityBreakdown() != null && !request.getQuantityBreakdown().isEmpty()) {
                int total = request.getQuantityBreakdown().stream()
                        .mapToInt(b -> b.getQuantity()).sum();
                if (total < 1 || total > outstanding) {
                    throw new BadRequestException(
                            "Tổng quantity breakdown admin (" + total
                                    + ") phải từ 1 đến số còn đang mượn ("
                                    + outstanding + ") cho thiết bị: "
                                    + equipment.getName());
                }
                if (pendingQty > 0 && total != pendingQty) {
                    throw new BadRequestException(
                            "Tổng quantity breakdown admin (" + total
                                    + ") phải bằng số user nộp trả (" + pendingQty + ").");
                }
                inventoryHelper.replacePendingQuantityBreakdown(detail, request.getQuantityBreakdown());
                pendingQty = inventoryHelper.pendingReturnQuantity(detail);
            }
            if (pendingQty < 1) {
                throw new BadRequestException(
                        "Không có số lượng pending để xác nhận trả: " + equipment.getName());
            }
            if (pendingQty > outstanding) {
                throw new BadRequestException(
                        "Số lượng pending (" + pendingQty + ") vượt quá số còn mượn ("
                                + outstanding + ").");
            }

            inventoryHelper.releaseReturnedDetailInventory(detail);

            // Capture pending breakdown rows BEFORE confirming — used for incident recording
            List<com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown> pendingBreakdowns =
                    detail.getQuantityBreakdown().stream()
                            .filter(com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown::isPending)
                            .toList();

            // Confirm pending breakdown rows
            pendingBreakdowns.forEach(b -> b.setPending(false));

            returnedUnits = pendingQty;
            detail.setOutstandingQuantity(outstanding - returnedUnits);
            detail.setReturnSubmittedAt(null);
            if (detail.getOutstandingQuantity() <= 0) {
                detail.setOutstandingQuantity(0);
                detail.setReturnConfirmedByAdmin(true);
            }

            // Ghi nhận sự cố DAMAGED / LOST cho thiết bị BY_QUANTITY
            for (var breakdown : pendingBreakdowns) {
                try {
                    if (breakdown.getCondition() == ItemCondition.DAMAGED && breakdown.getQuantity() > 0) {
                        borrowerIncidentService.recordDamagedFromQuantity(
                                borrowRequest, detail, breakdown.getQuantity(), null);
                    } else if (breakdown.getCondition() == ItemCondition.LOST && breakdown.getQuantity() > 0) {
                        borrowerIncidentService.recordLostFromQuantity(
                                borrowRequest, detail, breakdown.getQuantity(), null);
                    }
                } catch (Exception e) {
                    log.error("Failed to record DAMAGED/LOST incident for detail {}: {}",
                            detail.getId(), e.getMessage());
                }
            }
        } else {
            // BY_SERIAL — only SKUs with returnSubmittedAt and not yet confirmed
            List<com.capstone.campus_facility_management.entity.BorrowDetailSku> pendingSkus =
                    detail.getAssignedSkus().stream()
                            .filter(s -> s.getReturnSubmittedAt() != null && !s.isReturnConfirmedByAdmin())
                            .toList();
            inventoryHelper.snapshotLecturerSkuConditionsIfMissing(pendingSkus);
            if (request.getSkuConditions() != null && !request.getSkuConditions().isEmpty()) {
                Map<UUID, ItemCondition> overrideMap =
                        inventoryHelper.toSkuConditionMap(request.getSkuConditions());
                inventoryHelper.applySkuConditionsToDetail(detail, overrideMap);
            }

            if (pendingSkus.isEmpty()) {
                throw new BadRequestException(
                        "Không có serial đang chờ xác nhận trả: " + equipment.getName());
            }

            Map<UUID, SkuStatus> fromStatuses = new HashMap<>();
            for (BorrowDetailSku ds : pendingSkus) {
                if (ds.getEquipmentSku() != null) {
                    fromStatuses.put(ds.getEquipmentSku().getId(), ds.getEquipmentSku().getStatus());
                }
            }

            inventoryHelper.releaseReturnedDetailInventory(detail);

            for (BorrowDetailSku ds : pendingSkus) {
                EquipmentSku sku = ds.getEquipmentSku();
                if (sku != null) {
                    SkuStatus from = fromStatuses.getOrDefault(sku.getId(), SkuStatus.BORROWED);
                    SkuStatus to = sku.getStatus();
                    ItemCondition cond = ds.getReturnCondition();
                    SkuLogSource logSource = (cond == ItemCondition.DAMAGED || cond == ItemCondition.LOST)
                            ? SkuLogSource.BORROW_DAMAGED
                            : SkuLogSource.BORROW_RETURN;
                    skuLogService.logStatusChange(
                            sku,
                            from,
                            to,
                            adminId,
                            logSource,
                            "Admin xác nhận trả — đơn mượn " + borrowRequest.getId());
                }
                ds.setReturnConfirmedByAdmin(true);
                ds.setReturnSubmittedAt(null);
            }
            returnedUnits = pendingSkus.size();
            detail.setOutstandingQuantity(Math.max(0, outstanding - returnedUnits));
            detail.setReturnSubmittedAt(null);
            boolean allSkusReturned = detail.getAssignedSkus().stream()
                    .allMatch(com.capstone.campus_facility_management.entity.BorrowDetailSku::isReturnConfirmedByAdmin);
            if (allSkusReturned || detail.getOutstandingQuantity() <= 0) {
                detail.setOutstandingQuantity(0);
                detail.setReturnConfirmedByAdmin(true);
            }

            // Ghi nhận sự cố DAMAGED / LOST cho từng SKU BY_SERIAL
            for (var ds : pendingSkus) {
                try {
                    if (ds.getReturnCondition() == ItemCondition.DAMAGED) {
                        borrowerIncidentService.recordDamagedFromSerial(borrowRequest, detail, ds, null);
                    } else if (ds.getReturnCondition() == ItemCondition.LOST) {
                        borrowerIncidentService.recordLostFromSerial(borrowRequest, detail, ds, null);
                    }
                } catch (Exception e) {
                    log.error("Failed to record DAMAGED/LOST incident for detail {}, sku {}: {}",
                            detail.getId(),
                            ds.getEquipmentSku() != null ? ds.getEquipmentSku().getId() : "?",
                            e.getMessage());
                }
            }
        }

        if (request.getAdminNote() != null) {
            detail.setReturnNote(request.getAdminNote());
        }

        boolean fullyReturned = inventoryHelper.resolveStatusAfterReturnConfirm(borrowRequest);

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Return confirmed (early/partial ok): requestId={}, detailId={}, returnedUnits={}, status={}",
                requestId, detailId, returnedUnits, saved.getStatus());
        if (fullyReturned) {
            borrowNotificationService.onReturnCompleted(saved);
        }
        return borrowRequestMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ResolveShortageResponse resolveShortage(UUID requestId, UUID detailId, ResolveShortageDetailRequest request) {
        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.getStatus() != BorrowStatus.APPROVED) {
            throw new BadRequestException(
                    "Chỉ có thể cắt giảm thiếu hàng khi đơn ở trạng thái APPROVED. Trạng thái hiện tại: "
                            + borrowRequest.getStatus());
        }

        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);
        if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
            throw new BadRequestException("Dòng thiết bị này không hợp lệ để cắt giảm thiếu hàng.");
        }
        if (detail.isHandoverConfirmedByAdmin()) {
            throw new BadRequestException("Dòng thiết bị này đã hoàn tất bàn giao, không cần cắt giảm.");
        }

        int originalQty = detail.getRequestedQuantity();
        int held;
        Equipment equipment = detail.getEquipment();

        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            held = detail.getAssignedSkus() == null ? 0 : detail.getAssignedSkus().size();
        } else {
            detail.ensureOutstandingInitialized();
            held = detail.getOutstandingQuantity();
            if (held <= 0 && detail.getAssignedSkus() != null && !detail.getAssignedSkus().isEmpty()) {
                held = detail.getAssignedSkus().size();
            }
        }

        if (held >= originalQty) {
            throw new BadRequestException(
                    "Dòng này không còn thiếu hàng (đang giữ " + held + "/" + originalQty + ").");
        }
        if (held < 1) {
            throw new BadRequestException(
                    "Không thể cắt giảm — người mượn chưa nhận thiết bị nào cho dòng: "
                            + equipment.getName());
        }

        int reducedBy = originalQty - held;
        detail.setRequestedQuantity(held);
        detail.setOutstandingQuantity(held);
        detail.setHandoverConfirmedByAdmin(true);

        String note = request.getAdminNote().trim();
        String prefix = "[Cắt thiếu hàng A→B] ";
        detail.setReturnNote(detail.getReturnNote() != null && !detail.getReturnNote().isBlank()
                ? detail.getReturnNote() + "\n" + prefix + note
                : prefix + note);

        borrowRequestDetailRepository.save(detail);

        if (!inventoryHelper.promoteToBorrowedIfFullyHandedOver(borrowRequest)) {
            borrowRequestRepository.save(borrowRequest);
        }

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Shortage resolved: requestId={}, detailId={}, reducedBy={}, held={}",
                requestId, detailId, reducedBy, held);

        BorrowResponse response = borrowRequestMapper.toResponse(saved);
        return ResolveShortageResponse.builder()
                .borrow(response)
                .reducedBy(reducedBy)
                .held(held)
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helper
    // ─────────────────────────────────────────────────────────────────────────

    private List<BorrowStatus> resolveAdminHistoryStatuses(BorrowStatus status) {
        if (status == null) {
            return ADMIN_HISTORY_STATUSES;
        }
        if (!ADMIN_HISTORY_STATUSES.contains(status)) {
            throw new BadRequestException(
                    "History status must be one of: NOT_COLLECTED, RETURNED, REJECTED. Got: "
                            + status);
        }
        return List.of(status);
    }

    private List<BorrowStatus> resolveAdminActiveScope(BorrowStatus status) {
        if (status == null) {
            return ADMIN_ACTIVE_STATUSES;
        }
        if (!ADMIN_ACTIVE_STATUSES.contains(status)) {
            return List.of();
        }
        return List.of(status);
    }

    private AdminBorrowDateOption toBorrowDateOption(BorrowDateCountRow row) {
        return AdminBorrowDateOption.builder()
                .date(row.getBorrowDay())
                .count(row.getCnt() == null ? 0L : row.getCnt())
                .build();
    }

    private OffsetDateTime toBorrowDayStart(LocalDate date) {
        if (date == null) {
            return null;
        }
        return date.atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
    }

    private OffsetDateTime toBorrowDayEndExclusive(LocalDate date) {
        if (date == null) {
            return null;
        }
        return date.plusDays(1).atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
    }

    /**
     * Chuẩn hoá keyword admin: trim, bỏ prefix {@code #} của mã đơn rút gọn.
     * {@code null} = không lọc.
     */
    private String normalizeAdminSearchKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String normalized = keyword.trim();
        if (normalized.startsWith("#")) {
            normalized = normalized.substring(1).trim();
        }
        return normalized.isBlank() ? null : normalized;
    }

    private Page<BorrowResponse> mapToResponsePage(Page<BorrowRequest> page) {
        List<UUID> ids = page.getContent().stream()
                .map(BorrowRequest::getRequesterId)
                .distinct()
                .toList();
        Map<UUID, User> userMap = userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        return page.map(r -> {
            BorrowResponse resp = borrowRequestMapper.toResponse(r);
            User u = userMap.get(r.getRequesterId());
            if (u != null) {
                resp.setRequesterName(u.getFullName());
                resp.setRequesterEmail(u.getEmail());
                resp.setRequesterPhoneNumber(u.getPhoneNumber());
            }
            return resp;
        });
    }

    private void finalizeHandover(BorrowRequest borrowRequest, boolean collected, String adminNote) {
        if (collected) {
            List<BorrowRequestDetail> toHandOver = borrowRequest.getDetails().stream()
                    .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin()
                            && !d.isHandoverConfirmedByAdmin())
                    .toList();

            for (BorrowRequestDetail detail : toHandOver) {
                BorrowInventoryHelper.HandoverFulfillResult result =
                        inventoryHelper.fulfillWarehouseHandoverDetail(borrowRequest, detail);
                if (result.disapprovedDueToZero()) {
                    continue;
                }
                String equipmentName = detail.getEquipment().getName();
                if (result.unmet() > 0) {
                    borrowNotificationService.onHandoverShortage(
                            borrowRequest, detail, result.unmet(), equipmentName);
                    borrowNotificationService.onQuantityAutoReduced(
                            borrowRequest, detail, result.unmet(),
                            detail.getOriginalRequestedQuantity() != null
                                    ? detail.getOriginalRequestedQuantity()
                                    : (detail.getRequestedQuantity() + result.unmet()),
                            detail.getRequestedQuantity(), equipmentName);
                }
            }

            inventoryHelper.resolveApprovedHandoverOutcome(borrowRequest);
            if (!inventoryHelper.promoteToBorrowedIfFullyHandedOver(borrowRequest)) {
                log.info("Warehouse handover applied; request {} remains APPROVED — pending lines",
                        borrowRequest.getId());
            }
        } else {
            boolean anyAlreadyHandedOver = borrowRequest.getDetails().stream()
                    .anyMatch(BorrowRequestDetail::isHandoverConfirmedByAdmin);
            if (anyAlreadyHandedOver) {
                throw new BadRequestException(
                        "Một số dòng đã được bàn giao (kho hoặc A→B). "
                                + "Không thể ghi nhận không nhận toàn bộ đơn.");
            }
            inventoryHelper.releaseConfirmedLinesInventory(borrowRequest);
            BorrowStatus previous = borrowRequest.getStatus();
            borrowRequest.setStatus(BorrowStatus.NOT_COLLECTED);
            if (adminNote != null && !adminNote.isBlank()) {
                borrowRequest.setAdminNote(adminNote.trim());
            }
            // Lifecycle history (incident NOT_COLLECTED is recorded separately)
            borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.MARKED_NOT_COLLECTED,
                    previous, BorrowStatus.NOT_COLLECTED, null,
                    adminNote != null && !adminNote.isBlank()
                            ? adminNote.trim()
                            : "Đơn được đánh dấu không nhận thiết bị.");
        }
    }

    private BorrowRequestDetail findDetail(BorrowRequest borrowRequest, UUID detailId) {
        return borrowRequest.getDetails().stream()
                .filter(d -> d.getId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment line not found in this request: " + detailId));
    }

    /**
     * Xử lý từng dòng thiết bị cho đơn mượn khẩn cấp.
     * Khác với luồng thông thường: SKU được đặt thẳng sang BORROWED (không qua RESERVED).
     * Tất cả dòng được đánh dấu {@code confirmedByAdmin = true} ngay lập tức.
     * Validate tồn kho vật lý; chặn khi còn outstanding OVERDUE/RETURNING.
     */
    private void processUrgentBorrowItems(UrgentBorrowRequest request, BorrowRequest borrowRequest) {
        for (BorrowRequestLine item : request.getItems()) {
            Equipment equipment = equipmentRepository.findById(item.getEquipmentId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found with id: " + item.getEquipmentId()));

            if (!borrowRequestDetailRepository.findHeldOutstandingDetailsByEquipment(equipment.getId()).isEmpty()) {
                throw new ConflictException(
                        "Không thể tạo đơn khẩn cấp: " + equipment.getName()
                                + " còn đang quá hạn hoặc chờ xác nhận trả.");
            }

            BorrowRequestDetail detail = BorrowRequestDetail.builder()
                    .borrowRequest(borrowRequest)
                    .equipment(equipment)
                    .requestedQuantity(item.getQuantity())
                    .outstandingQuantity(item.getQuantity())
                    .confirmedByAdmin(true)
                    .handoverConfirmedByAdmin(true)
                    .build();

            if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
                processUrgentSerialItem(item, equipment, detail, borrowRequest);
            } else {
                processUrgentQuantityItem(item, equipment, borrowRequest);
            }

            borrowRequest.getDetails().add(detail);
        }
    }

    /**
     * BY_SERIAL khẩn cấp: chỉ SKU AVAILABLE trong kho, trừ availableQuantity.
     */
    private void processUrgentSerialItem(BorrowRequestLine item,
                                         Equipment equipment,
                                         BorrowRequestDetail detail,
                                         BorrowRequest borrowRequest) {
        OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(
                borrowRequest.getExpectedBorrowDate());
        OffsetDateTime returnDate = BorrowTimeWindowUtil.truncateToMinute(
                borrowRequest.getExpectedReturnDate());

        int physical = Math.max(0, equipment.getAvailableQuantity());
        if (item.getQuantity() > physical) {
            throw new ConflictException(
                    "Kho chỉ còn " + physical + " " + equipment.getName()
                            + " khả dụng (cần: " + item.getQuantity() + ").");
        }

        List<UUID> selectedIds = item.getSelectedSkuIds() == null
                ? Collections.emptyList()
                : item.getSelectedSkuIds();

        List<EquipmentSku> lockedSkus;

        if (selectedIds.isEmpty()) {
            List<UUID> pool = skuRepository.findSkuIdsWithNoOverlappingReservation(
                    equipment.getId(), borrowDate, returnDate, borrowTiming.turnoverBufferMinutes());
            if (pool.isEmpty()) {
                throw new ConflictException(
                        "Không đủ thiết bị AVAILABLE trong kho cho: " + equipment.getName());
            }
            Map<UUID, EquipmentSku> byId = skuRepository.findByIdIn(pool).stream()
                    .collect(Collectors.toMap(EquipmentSku::getId, s -> s));
            lockedSkus = new java.util.ArrayList<>();
            for (UUID id : pool) {
                EquipmentSku sku = byId.get(id);
                if (sku != null && sku.getStatus() == SkuStatus.AVAILABLE) {
                    lockedSkus.add(sku);
                    if (lockedSkus.size() == item.getQuantity()) {
                        break;
                    }
                }
            }
            if (lockedSkus.size() < item.getQuantity()) {
                throw new ConflictException(
                        "Kho chỉ còn " + lockedSkus.size() + " " + equipment.getName()
                                + " AVAILABLE (cần: " + item.getQuantity() + ").");
            }
        } else {
            if (selectedIds.size() != item.getQuantity()) {
                throw new BadRequestException(
                        "Number of selected SKU IDs must exactly match requested quantity for: "
                                + equipment.getName()
                                + ". Expected " + item.getQuantity()
                                + ", got " + selectedIds.size() + ".");
            }

            lockedSkus = skuRepository.findByIdIn(selectedIds);

            if (lockedSkus.size() != selectedIds.size()) {
                throw new ConflictException("One or more selected items were not found.");
            }

            boolean anyBlocked = lockedSkus.stream().anyMatch(s ->
                    s.getStatus() != SkuStatus.AVAILABLE
                            || skuRepository.existsOverlappingReservationForSku(
                                    s.getId(), borrowDate, returnDate,
                                    borrowTiming.turnoverBufferMinutes()));

            if (anyBlocked) {
                throw new ConflictException(
                        "Chỉ được chọn serial AVAILABLE trong kho cho đơn khẩn cấp.");
            }
        }

        for (EquipmentSku sku : lockedSkus) {
            sku.setStatus(SkuStatus.BORROWED);
            detail.getAssignedSkus().add(BorrowDetailSku.builder()
                    .borrowRequestDetail(detail)
                    .equipmentSku(sku)
                    .build());
        }
        equipment.setAvailableQuantity(Math.max(0, equipment.getAvailableQuantity() - lockedSkus.size()));
    }

    /**
     * BY_QUANTITY khẩn cấp: trừ tồn kho vật lý, không dùng remainingInWindow.
     */
    private void processUrgentQuantityItem(BorrowRequestLine item,
                                           Equipment equipment,
                                           BorrowRequest borrowRequest) {
        int physical = Math.max(0, equipment.getAvailableQuantity());
        if (item.getQuantity() > physical) {
            throw new ConflictException(
                    "Kho chỉ còn " + physical + " " + equipment.getName()
                            + " khả dụng (cần: " + item.getQuantity() + ").");
        }
        equipment.setAvailableQuantity(physical - item.getQuantity());
    }

    /**
     * Đánh dấu cờ {@code isConflict} trên từng {@link BorrowDetailResponse} trong danh sách responses.
     * Thực hiện một câu query duy nhất để lấy tập ID đang conflict, rồi set flag.
     */
    private void enrichWithConflictFlags(List<BorrowResponse> responses) {
        if (responses.isEmpty()) return;
        Set<UUID> conflictIds = borrowRequestDetailRepository
                .findAllConflictingDetailIds(borrowTiming.turnoverBufferMinutes()).stream()
                .map(UUID::fromString)
                .collect(java.util.stream.Collectors.toSet());
        if (conflictIds.isEmpty()) return;
        for (BorrowResponse resp : responses) {
            if (resp.getDetails() == null) continue;
            for (BorrowDetailResponse detail : resp.getDetails()) {
                if (conflictIds.contains(detail.getId())) {
                    detail.setConflict(true);
                }
            }
        }
    }
}
