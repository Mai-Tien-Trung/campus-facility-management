package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ConfirmHandoverRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.mapper.BorrowRequestMapper;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowAdminService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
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
    private final BorrowRequestMapper borrowRequestMapper;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;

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
        return mapToResponsePage(page);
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
            borrowRequest.setStatus(BorrowStatus.BORROWED);
        } else {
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
}
