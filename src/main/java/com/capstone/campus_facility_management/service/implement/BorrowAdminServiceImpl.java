package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ConfirmHandoverRequest;
import com.capstone.campus_facility_management.dto.request.borrow.UrgentBorrowRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowRequestLine;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowDetailResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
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
import com.capstone.campus_facility_management.service.BorrowAdminService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowOverdueService;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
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

    private static final List<BorrowStatus> ADMIN_HISTORY_STATUSES = List.of(
            BorrowStatus.NOT_COLLECTED,
            BorrowStatus.BORROWED,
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

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — lấy tất cả đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getAllBorrowRequests(BorrowStatus status, String keyword, Pageable pageable) {
        List<UUID> requesterIds = resolveRequesterIds(keyword);
        if (requesterIds != null && requesterIds.isEmpty()) {
            return Page.empty(pageable);
        }
        Page<BorrowRequest> page = borrowRequestRepository.findAllForAdmin(status, requesterIds, pageable);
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
    public Page<BorrowResponse> getBorrowHistory(BorrowStatus status, String keyword, Pageable pageable) {
        List<BorrowStatus> statuses = resolveAdminHistoryStatuses(status);

        List<UUID> requesterIds = resolveRequesterIds(keyword);
        if (requesterIds != null && requesterIds.isEmpty()) {
            return Page.empty(pageable);
        }

        Page<BorrowRequest> page = borrowRequestRepository.findAdminHistory(statuses, requesterIds, pageable);
        return mapToResponsePage(page);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — tạo đơn mượn khẩn cấp (bỏ qua DRAFT/PENDING/APPROVED)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse createUrgentBorrowRequest(UrgentBorrowRequest request, UUID adminId) {
        OffsetDateTime expectedBorrow = request.getExpectedBorrowDate();
        OffsetDateTime expectedReturn = request.getExpectedReturnDate();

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

        BorrowResponse response = borrowRequestMapper.toResponse(saved);
        response.setRequesterName(requester.getFullName());
        response.setRequesterEmail(requester.getEmail());
        return response;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — xác nhận từng dòng thiết bị
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse confirmBorrowDetail(UUID requestId, UUID detailId) {

        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (borrowRequest.getStatus() != BorrowStatus.PENDING) {
            throw new BadRequestException(
                    "Only PENDING requests can have items confirmed. Current status: "
                            + borrowRequest.getStatus());
        }

        BorrowRequestDetail detail = findDetail(borrowRequest, detailId);

        // Time-slot reservation: validate + assign SKUs by overlap window (not physical stock).
        inventoryHelper.reserveDetailInventoryOnConfirm(detail);

        detail.setConfirmedByAdmin(true);
        detail.setDisapprovedByAdmin(false);
        detail.setDisapproveNote(null);
        borrowRequestDetailRepository.save(detail);

        inventoryHelper.resolveRequestStatus(borrowRequest);

        return borrowRequestMapper.toResponse(borrowRequest);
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
            borrowOverdueService.validateWarehouseHandover(requestId);
        }
        finalizeHandover(borrowRequest, collected, request.getAdminNote());

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Handover finalized: id={}, collected={}, status={}",
                requestId, request.getCollected(), saved.getStatus());
        borrowNotificationService.onHandoverFinalized(saved, collected);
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
                                              ConfirmReturnDetailRequest request) {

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

        if (detail.isReturnConfirmedByAdmin()) {
            throw new BadRequestException("Dòng thiết bị này đã được xác nhận trả trước đó.");
        }

        Equipment equipment = detail.getEquipment();
        if (equipment.getManagementType() == ManagementType.BY_QUANTITY) {
            if (request.getQuantityBreakdown() != null && !request.getQuantityBreakdown().isEmpty()) {
                int total = request.getQuantityBreakdown().stream()
                        .mapToInt(b -> b.getQuantity()).sum();
                if (total != detail.getRequestedQuantity()) {
                    throw new BadRequestException(
                            "Tổng quantity breakdown admin (" + total + ") phải bằng số lượng mượn ("
                                    + detail.getRequestedQuantity() + ") cho thiết bị: "
                                    + equipment.getName());
                }
                inventoryHelper.replaceQuantityBreakdown(detail, request.getQuantityBreakdown());
            }
        } else {
            // BY_SERIAL — ghi đè tình trạng từng SKU nếu admin cung cấp
            if (request.getSkuConditions() != null && !request.getSkuConditions().isEmpty()) {
                Map<UUID, ItemCondition> overrideMap =
                        inventoryHelper.toSkuConditionMap(request.getSkuConditions());
                inventoryHelper.applySkuConditionsToDetail(detail, overrideMap);
            }
        }

        if (request.getAdminNote() != null) {
            detail.setReturnNote(request.getAdminNote());
        }

        inventoryHelper.releaseReturnedDetailInventory(detail);
        detail.setReturnConfirmedByAdmin(true);

        boolean allReturnConfirmed = borrowRequest.getDetails().stream()
                .filter(BorrowRequestDetail::isConfirmedByAdmin)
                .allMatch(d -> d.equals(detail) || d.isReturnConfirmedByAdmin());

        if (allReturnConfirmed) {
            borrowRequest.setStatus(BorrowStatus.RETURNED);
            log.info("All items return-confirmed — borrow request RETURNED: id={}", requestId);
        }

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Return confirmed: requestId={}, detailId={}", requestId, detailId);
        if (saved.getStatus() == BorrowStatus.RETURNED) {
            borrowNotificationService.onReturnCompleted(saved);
        }
        return borrowRequestMapper.toResponse(saved);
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
                    "History status must be one of: NOT_COLLECTED, BORROWED, RETURNED, REJECTED. Got: "
                            + status);
        }
        return List.of(status);
    }

    /**
     * @return null = no keyword filter; empty list = no matching users
     */
    private List<UUID> resolveRequesterIds(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String like = keyword.trim().toLowerCase();
        return userRepository.findAll().stream()
                .filter(u -> (u.getFullName() != null && u.getFullName().toLowerCase().contains(like))
                        || u.getEmail().toLowerCase().contains(like))
                .map(User::getId)
                .toList();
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
            }
            return resp;
        });
    }

    private void finalizeHandover(BorrowRequest borrowRequest, boolean collected, String adminNote) {
        if (collected) {
            inventoryHelper.markSkusBorrowed(borrowRequest);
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
            borrowRequest.setStatus(BorrowStatus.NOT_COLLECTED);
            if (adminNote != null && !adminNote.isBlank()) {
                borrowRequest.setAdminNote(adminNote.trim());
            }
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
     * Validate theo time-slot, không dùng kho vật lý.
     */
    private void processUrgentBorrowItems(UrgentBorrowRequest request, BorrowRequest borrowRequest) {
        for (BorrowRequestLine item : request.getItems()) {
            Equipment equipment = equipmentRepository.findById(item.getEquipmentId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found with id: " + item.getEquipmentId()));

            BorrowRequestDetail detail = BorrowRequestDetail.builder()
                    .borrowRequest(borrowRequest)
                    .equipment(equipment)
                    .requestedQuantity(item.getQuantity())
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
     * Xử lý thiết bị BY_SERIAL cho đơn mượn khẩn cấp.
     * Chọn SKU theo time-slot (không lọc AVAILABLE); trạng thái đặt thẳng sang BORROWED.
     */
    private void processUrgentSerialItem(BorrowRequestLine item,
                                         Equipment equipment,
                                         BorrowRequestDetail detail,
                                         BorrowRequest borrowRequest) {
        OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(
                borrowRequest.getExpectedBorrowDate());
        OffsetDateTime returnDate = BorrowTimeWindowUtil.truncateToMinute(
                borrowRequest.getExpectedReturnDate());

        int remaining = inventoryHelper.remainingInWindow(
                equipment.getId(), borrowDate, returnDate, borrowRequest.getId());
        if (item.getQuantity() > remaining) {
            throw new ConflictException(
                    "Trong khung thời gian này chỉ còn " + remaining + " "
                            + equipment.getName() + " khả dụng"
                            + " (cần: " + item.getQuantity() + ").");
        }

        List<UUID> selectedIds = item.getSelectedSkuIds() == null
                ? Collections.emptyList()
                : item.getSelectedSkuIds();

        List<EquipmentSku> lockedSkus;

        if (selectedIds.isEmpty()) {
            lockedSkus = inventoryHelper.findAndLockSkusWithNoOverlappingReservation(
                    equipment.getId(),
                    borrowDate,
                    returnDate,
                    item.getQuantity());

            if (lockedSkus.size() < item.getQuantity()) {
                throw new ConflictException(
                        "Not enough units free in this time window for equipment: " + equipment.getName()
                                + ". Available in window: " + lockedSkus.size()
                                + ", requested: " + item.getQuantity() + ".");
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
                    s.getStatus() == SkuStatus.DAMAGED
                            || s.getStatus() == SkuStatus.LOST
                            || s.getStatus() == SkuStatus.MAINTENANCE
                            || skuRepository.existsOverlappingReservationForSku(
                                    s.getId(), borrowDate, returnDate));

            if (anyBlocked) {
                throw new ConflictException(
                        "One or more selected items are unavailable in this time window.");
            }
        }

        int deducted = 0;
        for (EquipmentSku sku : lockedSkus) {
            if (sku.getStatus() == SkuStatus.AVAILABLE) {
                sku.setStatus(SkuStatus.BORROWED);
                deducted++;
            } else if (sku.getStatus() == SkuStatus.RESERVED) {
                sku.setStatus(SkuStatus.BORROWED);
                // availableQuantity already decremented when that SKU was reserved
            }
            // already BORROWED for non-overlapping window: leave status, just link
            BorrowDetailSku detailSku = BorrowDetailSku.builder()
                    .borrowRequestDetail(detail)
                    .equipmentSku(sku)
                    .build();
            detail.getAssignedSkus().add(detailSku);
        }
        if (deducted > 0) {
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() - deducted);
        }
    }

    /**
     * Xử lý thiết bị BY_QUANTITY cho đơn mượn khẩn cấp.
     * Validate theo time-slot; không trừ available_quantity.
     */
    private void processUrgentQuantityItem(BorrowRequestLine item,
                                           Equipment equipment,
                                           BorrowRequest borrowRequest) {
        OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(
                borrowRequest.getExpectedBorrowDate());
        OffsetDateTime returnDate = BorrowTimeWindowUtil.truncateToMinute(
                borrowRequest.getExpectedReturnDate());

        int remaining = inventoryHelper.remainingInWindow(
                equipment.getId(), borrowDate, returnDate, borrowRequest.getId());
        if (item.getQuantity() > remaining) {
            throw new ConflictException(
                    "Trong khung thời gian này chỉ còn " + remaining + " "
                            + equipment.getName() + " khả dụng"
                            + " (cần: " + item.getQuantity() + ").");
        }
    }

    /**
     * Đánh dấu cờ {@code isConflict} trên từng {@link BorrowDetailResponse} trong danh sách responses.
     * Thực hiện một câu query duy nhất để lấy tập ID đang conflict, rồi set flag.
     */
    private void enrichWithConflictFlags(List<BorrowResponse> responses) {
        if (responses.isEmpty()) return;
        Set<UUID> conflictIds = borrowRequestDetailRepository.findAllConflictingDetailIds().stream()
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
