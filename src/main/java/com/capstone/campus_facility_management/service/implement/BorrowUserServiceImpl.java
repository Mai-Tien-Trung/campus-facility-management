package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowRequestLine;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowRequestPayload;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.QuantityBreakdownRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ReturnEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.mapper.BorrowRequestMapper;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.CloudinaryService;
import com.capstone.campus_facility_management.service.BorrowUserService;
import com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowUserServiceImpl implements BorrowUserService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final EquipmentRepository equipmentRepository;
    private final BorrowRequestMapper borrowRequestMapper;
    private final CloudinaryService cloudinaryService;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;
    private final EquipmentBorrowPenaltyService equipmentBorrowPenaltyService;
    private final com.capstone.campus_facility_management.service.UserBlacklistService blacklistService;
    private final com.capstone.campus_facility_management.service.BorrowExtensionService borrowExtensionService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;

    /**
     * Các trạng thái được coi là "đã vào lịch sử" của user.
     *
     * <p><b>Sửa 19/08/2026.</b> Tập cũ vừa thiếu vừa thừa:</p>
     * <ul>
     *   <li><b>Thiếu {@code CANCELLED}</b> — user tự hủy đơn xong thì đơn biến mất
     *       khỏi cả trang đang mượn lẫn trang lịch sử, không còn chỗ nào tra lại
     *       được. Đây là trạng thái kết thúc hợp lệ nên phải nằm trong lịch sử.</li>
     *   <li><b>Thừa {@code APPROVED}</b> — đơn mới được duyệt vẫn đang chờ tới lấy
     *       thiết bị, chưa kết thúc gì cả. Nó thuộc trang đơn đang xử lý.</li>
     * </ul>
     *
     * <p>Giữ lại {@code BORROWED} và {@code RETURNING} vì đây là hai trạng thái
     * đang diễn ra — FE trang lịch sử tự lọc bỏ chúng, còn client khác vẫn có thể
     * cần xem toàn bộ dòng thời gian của một đơn. Không thêm {@code DRAFT} và
     * {@code PENDING} vì đơn còn có thể sửa/đang chờ duyệt thì chưa có gì để ghi
     * nhận, và không thêm {@code OVERDUE} vì đơn quá hạn vẫn chưa trả xong.</p>
     */
    private static final List<BorrowStatus> HISTORY_STATUSES = List.of(
            BorrowStatus.BORROWED,
            BorrowStatus.RETURNING,
            BorrowStatus.RETURNED,
            BorrowStatus.NOT_COLLECTED,
            BorrowStatus.REJECTED,
            BorrowStatus.CANCELLED
    );

    // ─────────────────────────────────────────────────────────────────────────
    // Tạo đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse createBorrowRequest(BorrowCreateRequest request, UUID requesterId) {
        validateBorrowDates(request);
        
        // Check user credibility before allowing new borrow request
        equipmentBorrowPenaltyService.checkBorrowEligibility(requesterId);
        
        // Check if user is blacklisted
        blacklistService.checkNotBlacklisted(requesterId, "tạo yêu cầu mượn thiết bị mới");

        // DRAFT: chiếm slot theo thời gian ngay khi tạo (tính vào overlappingDemand).
        // KHÔNG lock kho vật lý (availableQuantity / SKU) — chỉ admin confirm mới lock.
        // Admin không thấy DRAFT; scheduler tự chuyển sang PENDING sau khi hết cửa sổ.
        BorrowRequest borrowRequest = BorrowRequest.builder()
                .requesterId(requesterId)
                .status(BorrowStatus.DRAFT)
                .eventPurpose(request.getEventPurpose())
                .eventLocation(request.getEventLocation().trim())
                .expectedBorrowDate(BorrowTimeWindowUtil.truncateToMinute(request.getExpectedBorrowDate()))
                .expectedReturnDate(BorrowTimeWindowUtil.truncateToMinute(request.getExpectedReturnDate()))
                .build();

        buildDraftItems(request, borrowRequest);

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("DRAFT created: id={}, requester={}, items={}", saved.getId(), requesterId, saved.getDetails().size());
        borrowRequestHistoryService.record(saved, BorrowRequestHistoryAction.CREATED,
                null, BorrowStatus.DRAFT, requesterId, "Tạo đơn mượn (DRAFT).");
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Lấy danh sách / chi tiết
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getMyBorrowRequests(UUID requesterId, BorrowStatus status, Pageable pageable) {
        return borrowRequestRepository
                .findByRequesterIdAndStatus(requesterId, status, pageable)
                .map(borrowRequestMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public BorrowResponse getBorrowRequestById(UUID id, UUID requesterId) {
        BorrowRequest request = borrowRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + id));

        if (!request.getRequesterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + id);
        }

        return borrowRequestMapper.toResponse(request);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getBorrowHistory(UUID requesterId, Pageable pageable) {
        return borrowRequestRepository
                .findHistoryByRequesterId(requesterId, HISTORY_STATUSES, pageable)
                .map(borrowRequestMapper::toResponse);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Cập nhật đơn mượn (chỉ khi DRAFT và còn trong cửa sổ chỉnh sửa)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse updateBorrowRequest(UUID id, BorrowUpdateRequest request, UUID requesterId) {
        blacklistService.checkNotBlacklisted(requesterId, "chỉnh sửa đơn mượn thiết bị");
        BorrowRequest borrowRequest = findOwnedDraftRequest(id, requesterId);
        validateBorrowDates(request);

        // DRAFT chưa lock kho vật lý → chỉ cần xóa dòng cũ và rebuild.
        // Thời gian và thiết bị thay đổi → slot cũ giải phóng, slot mới được chiếm (qua time-window check).
        borrowRequest.getDetails().clear();

        borrowRequest.setEventPurpose(request.getEventPurpose());
        borrowRequest.setEventLocation(request.getEventLocation().trim());
        borrowRequest.setExpectedBorrowDate(BorrowTimeWindowUtil.truncateToMinute(request.getExpectedBorrowDate()));
        borrowRequest.setExpectedReturnDate(BorrowTimeWindowUtil.truncateToMinute(request.getExpectedReturnDate()));

        buildDraftItems(request, borrowRequest);

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("DRAFT updated: id={}, requester={}", saved.getId(), requesterId);
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Huỷ đơn mượn (chỉ khi DRAFT và còn trong cửa sổ chỉnh sửa)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void cancelBorrowRequest(UUID id, UUID requesterId) {
        BorrowRequest borrowRequest = findOwnedDraftRequest(id, requesterId);
        // DRAFT không lock kho vật lý → không cần release inventory.
        // Slot theo thời gian tự giải phóng khi đơn sang CANCELLED (không còn trong overlappingDemand).
        BorrowStatus previous = borrowRequest.getStatus();
        borrowRequest.setStatus(BorrowStatus.CANCELLED);
        borrowRequestRepository.save(borrowRequest);
        log.info("DRAFT cancelled: id={}, requester={}", id, requesterId);
        borrowRequestHistoryService.record(borrowRequest, BorrowRequestHistoryAction.CANCELLED,
                previous, BorrowStatus.CANCELLED, requesterId, "Người mượn hủy đơn DRAFT.");
        // DRAFT finalized → revalidate any extension waiting on this request.
        borrowExtensionService.revalidateWaitingExtensions(id);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Gửi ngay — chuyển DRAFT → PENDING không cần đợi hết 30 phút
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse submitDraftRequest(UUID id, UUID requesterId) {
        blacklistService.checkNotBlacklisted(requesterId, "gửi đơn mượn thiết bị cho Admin duyệt");
        BorrowRequest request = borrowRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + id));

        if (!request.getRequesterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + id);
        }

        if (request.getStatus() != BorrowStatus.DRAFT) {
            throw new BadRequestException(
                    "Chỉ có thể gửi đơn đang ở trạng thái DRAFT. Trạng thái hiện tại: " + request.getStatus());
        }

        BorrowStatus previous = request.getStatus();
        request.setStatus(BorrowStatus.PENDING);
        BorrowRequest saved = borrowRequestRepository.save(request);
        log.info("DRAFT→PENDING (manual submit): id={}, requester={}", id, requesterId);
        borrowRequestHistoryService.record(saved, BorrowRequestHistoryAction.SUBMITTED,
                previous, BorrowStatus.PENDING, requesterId, "Người mượn gửi đơn (DRAFT → PENDING).");
        borrowNotificationService.onRequestCreated(saved);
        // DRAFT left the draft pool → revalidate any extension waiting on it.
        borrowExtensionService.revalidateWaitingExtensions(id);
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Trả thiết bị (user nộp đơn trả, kèm ảnh — trạng thái → RETURNING)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse returnEquipment(UUID requestId, UUID requesterId,
                                          ReturnEquipmentRequest request,
                                          Map<String, MultipartFile> imageFiles) {

        BorrowRequest borrowRequest = borrowRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + requestId));

        if (!borrowRequest.getRequesterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + requestId);
        }

        if (borrowRequest.getStatus() != BorrowStatus.BORROWED
                && borrowRequest.getStatus() != BorrowStatus.OVERDUE) {
            throw new BadRequestException(
                    "Chỉ có thể trả thiết bị khi đơn ở trạng thái BORROWED hoặc OVERDUE. "
                            + "Trạng thái hiện tại: " + borrowRequest.getStatus());
        }

        OffsetDateTime submittedAt = OffsetDateTime.now();
        boolean anyItemProcessed = false;

        for (ReturnEquipmentRequest.ReturnItemRequest item : request.getItems()) {

            BorrowRequestDetail detail = borrowRequest.getDetails().stream()
                    .filter(d -> d.getId().equals(item.getDetailId()))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment line not found in this request: " + item.getDetailId()));

            if (!detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
                throw new BadRequestException(
                        "Dòng thiết bị không hợp lệ để trả: " + detail.getEquipment().getName());
            }
            detail.ensureOutstandingInitialized();
            if (detail.isReturnConfirmedByAdmin() || detail.effectiveOutstandingQuantity() <= 0) {
                throw new BadRequestException(
                        "Dòng thiết bị đã trả hết: " + detail.getEquipment().getName());
            }
            if (detail.getReturnSubmittedAt() != null) {
                throw new BadRequestException(
                        "Dòng đang chờ admin xác nhận trả: " + detail.getEquipment().getName()
                                + ". Vui lòng chờ xác nhận trước khi nộp trả thêm.");
            }

            MultipartFile imageFile = resolveReturnImage(imageFiles, item.getDetailId());
            if (imageFile != null && !imageFile.isEmpty()) {
                String imageUrl = cloudinaryService.uploadFile(imageFile, "borrow-returns");
                detail.setReturnImageUrl(imageUrl);
            } else if (imageFiles != null && !imageFiles.isEmpty()) {
                log.warn("No return image bound for detail {} (received keys: {})",
                        item.getDetailId(), imageFiles.keySet());
            }

            detail.setReturnNote(item.getNote());

            Equipment equipment = detail.getEquipment();
            if (equipment.getManagementType() == ManagementType.BY_QUANTITY) {
                List<QuantityBreakdownRequest> breakdown = item.getQuantityBreakdown();
                if (breakdown == null || breakdown.isEmpty()) {
                    throw new BadRequestException(
                            "quantityBreakdown là bắt buộc với thiết bị BY_QUANTITY: "
                                    + equipment.getName());
                }
                int total = breakdown.stream().mapToInt(QuantityBreakdownRequest::getQuantity).sum();
                int outstanding = detail.effectiveOutstandingQuantity();
                if (total < 1 || total > outstanding) {
                    throw new BadRequestException(
                            "Số lượng trả (" + total + ") phải từ 1 đến số còn đang mượn ("
                                    + outstanding + ") cho thiết bị: "
                                    + equipment.getName());
                }
                inventoryHelper.replacePendingQuantityBreakdown(detail, breakdown);
                inventoryHelper.mergeLecturerQuantitySnapshot(detail, breakdown);
                detail.setReturnSubmittedAt(submittedAt);
            } else {
                if (item.getSkuConditions() == null || item.getSkuConditions().isEmpty()) {
                    throw new BadRequestException(
                            "skuConditions là bắt buộc với thiết bị BY_SERIAL: "
                                    + equipment.getName());
                }
                Map<UUID, ItemCondition> conditionMap =
                        inventoryHelper.toSkuConditionMap(item.getSkuConditions());
                // Validate all SKUs belong to this line
                for (UUID skuId : conditionMap.keySet()) {
                    boolean belongs = detail.getAssignedSkus().stream()
                            .anyMatch(s -> s.getEquipmentSku() != null
                                    && skuId.equals(s.getEquipmentSku().getId()));
                    if (!belongs) {
                        throw new BadRequestException(
                                "SKU không thuộc dòng thiết bị này: " + skuId);
                    }
                }
                inventoryHelper.submitSkuReturnConditions(detail, conditionMap, submittedAt);
                detail.setReturnSubmittedAt(submittedAt);
            }
            anyItemProcessed = true;
        }

        if (!anyItemProcessed) {
            throw new BadRequestException("Phải chọn ít nhất một thiết bị để trả.");
        }

        BorrowStatus previous = borrowRequest.getStatus();
        borrowRequest.setStatus(BorrowStatus.RETURNING);
        // actualReturnDate only when fully RETURNED (admin confirm)

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        borrowExtensionService.cancelOpenExtensionsForBorrow(
                requestId, "Đơn mượn đã được nộp trả nên yêu cầu gia hạn bị huỷ.");
        log.info("Early/partial return submitted: requestId={}, requesterId={}", requestId, requesterId);
        if (previous != BorrowStatus.RETURNING) {
            borrowRequestHistoryService.record(saved, BorrowRequestHistoryAction.RETURN_SUBMITTED,
                    previous, BorrowStatus.RETURNING, requesterId, "Người mượn nộp trả thiết bị.");
        }
        borrowNotificationService.onReturnSubmitted(saved);
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers — borrow payload processing
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Validates that expectedReturnDate is strictly after expectedBorrowDate AND
     * is at least {@code app.borrow.request.min-borrow-duration} after expectedBorrowDate.
     * Accepts the abstract payload so it works for both create and update.
     */
    private void validateBorrowDates(BorrowRequestPayload payload) {
        OffsetDateTime borrow = BorrowTimeWindowUtil.truncateToMinute(payload.getExpectedBorrowDate());
        OffsetDateTime ret = BorrowTimeWindowUtil.truncateToMinute(payload.getExpectedReturnDate());

        if (!borrow.isBefore(ret)) {
            throw new BadRequestException("Ngày trả phải sau ngày mượn.");
        }

        Duration minDuration = borrowTiming.getRequest().getMinBorrowDuration();
        if (ret.isBefore(borrow.plus(minDuration))) {
            String label = DurationDisplayUtil.formatVietnamese(minDuration);
            throw new BadRequestException(
                    "Thời gian trả phải cách thời gian mượn ít nhất " + label + ".");
        }
    }

    /**
     * Xây dựng danh sách {@link BorrowRequestDetail} cho đơn DRAFT.
     * Chiếm slot theo SUM demand trong khung mượn (overlap expectedBorrow/Return).
     *
     * <p>Hard-block khi {@code remaining < quantity} — trừ race: đã có đơn overlap khung mượn
     * được tạo ({@code created_at}) trong <strong>cùng phút</strong> với thời điểm hiện tại.</p>
     */
    private void buildDraftItems(BorrowRequestPayload payload, BorrowRequest borrowRequest) {
        OffsetDateTime borrowDate = BorrowTimeWindowUtil.truncateToMinute(payload.getExpectedBorrowDate());
        OffsetDateTime returnDate = BorrowTimeWindowUtil.truncateToMinute(payload.getExpectedReturnDate());
        OffsetDateTime creationMinute = BorrowTimeWindowUtil.truncateToMinute(OffsetDateTime.now());

        for (BorrowRequestLine item : payload.getItems()) {
            Equipment equipment = equipmentRepository.findById(item.getEquipmentId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found with id: " + item.getEquipmentId()));

            int capacity = inventoryHelper.usableCapacity(equipment);
            if (item.getQuantity() > capacity) {
                throw new ConflictException(
                        "Số lượng yêu cầu (" + item.getQuantity() + ") vượt quá số thiết bị khả dụng ("
                                + capacity + ") cho: " + equipment.getName() + ".");
            }

            int remaining = inventoryHelper.remainingInWindow(
                    equipment.getId(), borrowDate, returnDate, borrowRequest.getId());
            boolean sameMinuteRace = false;

            if (remaining < item.getQuantity()) {
                sameMinuteRace = borrowRequestDetailRepository.existsOverlappingInSameCreationMinute(
                        equipment.getId(), borrowDate, returnDate, creationMinute, borrowRequest.getId());
                if (!sameMinuteRace) {
                    throw new ConflictException(
                            "Trong khung thời gian này chỉ còn " + Math.max(0, remaining) + " "
                                    + equipment.getName() + " khả dụng"
                                    + " (cần: " + item.getQuantity() + ")."
                                    + " Vui lòng chọn số lượng nhỏ hơn hoặc khung giờ khác.");
                }
            }

            borrowRequest.getDetails().add(BorrowRequestDetail.builder()
                    .borrowRequest(borrowRequest)
                    .equipment(equipment)
                    .requestedQuantity(item.getQuantity())
                    .outstandingQuantity(item.getQuantity())
                    .build());
        }
    }

    /**
     * Tìm đơn mượn theo id, kiểm tra chủ sở hữu, trạng thái DRAFT và còn trong cửa sổ chỉnh sửa.
     * Dùng chung cho update và cancel.
     */
    private BorrowRequest findOwnedDraftRequest(UUID id, UUID requesterId) {
        BorrowRequest request = borrowRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + id));

        if (!request.getRequesterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + id);
        }

        var draftWindow = borrowTiming.getDraft().getWindowPeriod();
        String draftWindowLabel = DurationDisplayUtil.formatVietnamese(draftWindow);

        if (request.getStatus() != BorrowStatus.DRAFT) {
            throw new BadRequestException(
                    "Chỉ có thể sửa/hủy đơn trong vòng " + draftWindowLabel
                            + " sau khi tạo. Trạng thái hiện tại: " + request.getStatus());
        }

        OffsetDateTime editDeadline = request.getCreatedAt().plus(draftWindow);
        if (OffsetDateTime.now().isAfter(editDeadline)) {
            throw new BadRequestException(
                    "Đã hết thời gian chỉnh sửa. Đơn chỉ có thể được sửa hoặc hủy trong vòng "
                            + draftWindowLabel + " sau khi tạo.");
        }

        return request;
    }

    private static MultipartFile resolveReturnImage(Map<String, MultipartFile> imageFiles, UUID detailId) {
        if (imageFiles == null || imageFiles.isEmpty() || detailId == null) {
            return null;
        }
        String expectedKey = "image_" + detailId;
        MultipartFile exact = imageFiles.get(expectedKey);
        if (exact != null && !exact.isEmpty()) {
            return exact;
        }
        String expectedSuffix = detailId.toString();
        for (Map.Entry<String, MultipartFile> entry : imageFiles.entrySet()) {
            String key = entry.getKey();
            MultipartFile file = entry.getValue();
            if (file == null || file.isEmpty() || key == null) {
                continue;
            }
            if (key.equalsIgnoreCase(expectedKey) || key.endsWith(expectedSuffix)) {
                return file;
            }
        }
        return null;
    }

}
