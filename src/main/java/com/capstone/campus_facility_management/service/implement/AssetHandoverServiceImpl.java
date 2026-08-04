package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.handover.CreateHandoverRequest;
import com.capstone.campus_facility_management.dto.request.handover.DecideHandoverRequest;
import com.capstone.campus_facility_management.dto.response.handover.AssetHandoverResponse;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest.HandoverStatus;
import com.capstone.campus_facility_management.entity.AssetHandoverSku;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.AssetHandoverRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.AssetHandoverService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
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

        return AssetHandoverRequest.builder()
                .fromBorrow(fromBorrow)
                .toBorrow(toBorrow)
                .fromDetail(fromDetail)
                .toDetail(toDetail)
                .equipment(fromDetail.getEquipment())
                .managementType(ManagementType.BY_QUANTITY)
                .transferQuantity(req.getTransferQuantity())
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
            handoverSkus.add(AssetHandoverSku.builder()
                    .handoverRequest(handover)
                    .sku(sku)
                    .skuCode(sku.getSkuCode())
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
            processAccept(handover, requesterId);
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
     */
    private void processAccept(AssetHandoverRequest handover, UUID decidedBy) {
        handover.setStatus(HandoverStatus.ACCEPTED);
        handover.setDecidedAt(OffsetDateTime.now());
        handover.setDecidedBy(decidedBy);

        BorrowRequest fromBorrow = handover.getFromBorrow();
        BorrowRequest toBorrow = handover.getToBorrow();
        BorrowRequestDetail fromDetail = handover.getFromDetail();
        BorrowRequestDetail toDetail = handover.getToDetail();

        if (handover.getManagementType() == ManagementType.BY_SERIAL) {
            transferSkus(handover, fromDetail, toDetail, decidedBy);
        } else {
            transferQuantity(handover, fromDetail, toDetail);
        }

        // Mark toDetail as handed over via A→B (not yet request-level BORROWED unless all lines done)
        toDetail.setConfirmedByAdmin(true);
        toDetail.setHandoverConfirmedByAdmin(true);
        detailRepository.save(toDetail);

        // A's detail: mark return confirmed
        fromDetail.setReturnConfirmedByAdmin(true);
        detailRepository.save(fromDetail);

        // Check if all details of fromBorrow are resolved
        boolean allFromResolved = fromBorrow.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .allMatch(BorrowRequestDetail::isReturnConfirmedByAdmin);

        if (allFromResolved) {
            fromBorrow.setStatus(BorrowStatus.RETURNED);
            fromBorrow.setActualReturnDate(OffsetDateTime.now());
            borrowRequestRepository.save(fromBorrow);
            log.info("Borrow {} completed via handover acceptance", fromBorrow.getId());
        }

        // B → BORROWED only when every confirmed line has been handed over
        boolean allToHandedOver = toBorrow.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .allMatch(BorrowRequestDetail::isHandoverConfirmedByAdmin);

        if (allToHandedOver) {
            toBorrow.setStatus(BorrowStatus.BORROWED);
            borrowRequestRepository.save(toBorrow);
            log.info("Borrow {} set to BORROWED — all lines handed over via A→B", toBorrow.getId());
        } else {
            // Stay APPROVED while remaining lines await warehouse (or further A→B) handover
            if (toBorrow.getStatus() != BorrowStatus.APPROVED) {
                toBorrow.setStatus(BorrowStatus.APPROVED);
            }
            borrowRequestRepository.save(toBorrow);
            log.info("Borrow {} remains APPROVED — pending lines still await handover", toBorrow.getId());
        }
    }

    private void transferSkus(AssetHandoverRequest handover, BorrowRequestDetail fromDetail,
                               BorrowRequestDetail toDetail, UUID decidedBy) {
        Set<UUID> handoverSkuIds = handover.getSkus().stream()
                .map(hs -> hs.getSku().getId())
                .collect(Collectors.toSet());

        // Remove SKU assignments from fromDetail, add to toDetail
        List<BorrowDetailSku> toTransfer = fromDetail.getAssignedSkus().stream()
                .filter(ds -> handoverSkuIds.contains(ds.getEquipmentSku().getId()))
                .toList();

        // Pre-compute existing SKU IDs in B's detail to avoid duplicates from time-slot reservation
        Set<UUID> existingToDetailSkuIds = toDetail.getAssignedSkus().stream()
                .filter(ds -> ds.getEquipmentSku() != null)
                .map(ds -> ds.getEquipmentSku().getId())
                .collect(Collectors.toSet());

        for (BorrowDetailSku ds : toTransfer) {
            // Remove from A
            fromDetail.getAssignedSkus().remove(ds);

            // B's detail may already have a BorrowDetailSku for this SKU from the time-slot reservation
            // (reserveOnConfirm selects BORROWED SKUs when A's window doesn't overlap B's window).
            // In that case, reuse the existing assignment — just log the transfer and move on.
            boolean alreadyInB = existingToDetailSkuIds.contains(ds.getEquipmentSku().getId());

            if (!alreadyInB) {
                // SKU not yet in B's detail — create a new assignment
                BorrowDetailSku newAssignment = BorrowDetailSku.builder()
                        .borrowRequestDetail(toDetail)
                        .equipmentSku(ds.getEquipmentSku())
                        .build();
                toDetail.getAssignedSkus().add(newAssignment);
                existingToDetailSkuIds.add(ds.getEquipmentSku().getId());
            }

            // Log SKU ownership transition in both cases (stays BORROWED, ownership A→B)
            skuLogService.logStatusChange(
                    ds.getEquipmentSku(),
                    SkuStatus.BORROWED,
                    SkuStatus.BORROWED,
                    decidedBy,
                    SkuLogSource.ASSET_HANDOVER,
                    "Bàn giao từ đơn " + fromDetail.getBorrowRequest().getId()
                            + " sang đơn " + toDetail.getBorrowRequest().getId());
        }
    }

    private void transferQuantity(AssetHandoverRequest handover, BorrowRequestDetail fromDetail,
                                   BorrowRequestDetail toDetail) {
        int qty = handover.getTransferQuantity();
        // B gets the quantity (toDetail already has requestedQuantity set by user)
        // Equipment available_quantity stays the same (still being borrowed)
        log.info("BY_QUANTITY handover: {} units transferred from detail {} to detail {}",
                qty, fromDetail.getId(), toDetail.getId());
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
}
