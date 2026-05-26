package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowAdminServiceImpl implements BorrowAdminService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final UserRepository userRepository;
    private final BorrowRequestMapper borrowRequestMapper;
    private final BorrowInventoryHelper inventoryHelper;

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — lấy tất cả đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getAllBorrowRequests(BorrowStatus status, String keyword, Pageable pageable) {

        List<UUID> requesterIds = null;

        if (keyword != null && !keyword.isBlank()) {
            String like = keyword.trim().toLowerCase();
            requesterIds = userRepository.findAll().stream()
                    .filter(u -> (u.getFullName() != null && u.getFullName().toLowerCase().contains(like))
                            || u.getEmail().toLowerCase().contains(like))
                    .map(User::getId)
                    .toList();

            if (requesterIds.isEmpty()) {
                return Page.empty(pageable);
            }
        }

        Page<BorrowRequest> page = borrowRequestRepository.findAllForAdmin(status, requesterIds, pageable);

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
            if (request.getFinalCondition() != null) {
                detail.setReturnCondition(request.getFinalCondition());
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
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helper
    // ─────────────────────────────────────────────────────────────────────────

    private BorrowRequestDetail findDetail(BorrowRequest borrowRequest, UUID detailId) {
        return borrowRequest.getDetails().stream()
                .filter(d -> d.getId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment line not found in this request: " + detailId));
    }
}
