package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowRequestLine;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowRequestPayload;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.QuantityBreakdownRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ReturnEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.mapper.BorrowRequestMapper;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.CloudinaryService;
import com.capstone.campus_facility_management.service.BorrowUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowUserServiceImpl implements BorrowUserService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final BorrowRequestMapper borrowRequestMapper;
    private final CloudinaryService cloudinaryService;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;

    private static final List<BorrowStatus> HISTORY_STATUSES = List.of(
            BorrowStatus.APPROVED,
            BorrowStatus.BORROWED,
            BorrowStatus.NOT_COLLECTED,
            BorrowStatus.RETURNING,
            BorrowStatus.RETURNED,
            BorrowStatus.REJECTED
    );

    // ─────────────────────────────────────────────────────────────────────────
    // Tạo đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse createBorrowRequest(BorrowCreateRequest request, UUID requesterId) {
        validateBorrowDates(request);

        // Đơn bắt đầu ở DRAFT — user có cửa sổ chỉnh sửa (app.borrow.draft.window-period) để sửa/hủy.
        // Admin không thấy DRAFT; scheduler tự chuyển sang PENDING sau khi hết cửa sổ.
        BorrowRequest borrowRequest = BorrowRequest.builder()
                .requesterId(requesterId)
                .status(BorrowStatus.DRAFT)
                .eventPurpose(request.getEventPurpose())
                .eventLocation(request.getEventLocation().trim())
                .expectedBorrowDate(request.getExpectedBorrowDate())
                .expectedReturnDate(request.getExpectedReturnDate())
                .build();

        processBorrowItems(request, borrowRequest);

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Borrow request created as DRAFT: id={}, requester={}, items={}, editDeadline={}",
                saved.getId(), requesterId, saved.getDetails().size(),
                saved.getCreatedAt() != null
                        ? saved.getCreatedAt().plus(borrowTiming.getDraft().getWindowPeriod()) : "unknown");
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
        BorrowRequest borrowRequest = findOwnedDraftRequest(id, requesterId);
        validateBorrowDates(request);

        inventoryHelper.releaseInventory(borrowRequest);
        borrowRequest.getDetails().clear();

        borrowRequest.setEventPurpose(request.getEventPurpose());
        borrowRequest.setEventLocation(request.getEventLocation().trim());
        borrowRequest.setExpectedBorrowDate(request.getExpectedBorrowDate());
        borrowRequest.setExpectedReturnDate(request.getExpectedReturnDate());

        processBorrowItems(request, borrowRequest);

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Borrow request updated: id={}, requester={}", saved.getId(), requesterId);
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Huỷ đơn mượn (chỉ khi DRAFT và còn trong cửa sổ chỉnh sửa)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void cancelBorrowRequest(UUID id, UUID requesterId) {
        BorrowRequest borrowRequest = findOwnedDraftRequest(id, requesterId);
        inventoryHelper.releaseInventory(borrowRequest);
        borrowRequest.setStatus(BorrowStatus.CANCELLED);
        borrowRequestRepository.save(borrowRequest);
        // DRAFT bị hủy: admin chưa biết → không gửi thông báo hủy cho admin.
        log.info("Borrow request cancelled (was DRAFT): id={}, requester={}", id, requesterId);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Gửi ngay — chuyển DRAFT → PENDING không cần đợi hết 30 phút
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse submitDraftRequest(UUID id, UUID requesterId) {
        BorrowRequest request = borrowRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + id));

        if (!request.getRequesterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + id);
        }

        if (request.getStatus() != BorrowStatus.DRAFT) {
            throw new BadRequestException(
                    "Chỉ có thể gửi đơn đang ở trạng thái DRAFT. Trạng thái hiện tại: " + request.getStatus());
        }

        request.setStatus(BorrowStatus.PENDING);
        BorrowRequest saved = borrowRequestRepository.save(request);
        log.info("DRAFT→PENDING (manual submit): id={}, requester={}", id, requesterId);
        borrowNotificationService.onRequestCreated(saved);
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

        if (borrowRequest.getStatus() != BorrowStatus.BORROWED) {
            throw new BadRequestException(
                    "Chỉ có thể trả thiết bị khi đơn ở trạng thái BORROWED. "
                            + "Trạng thái hiện tại: " + borrowRequest.getStatus());
        }

        for (ReturnEquipmentRequest.ReturnItemRequest item : request.getItems()) {

            BorrowRequestDetail detail = borrowRequest.getDetails().stream()
                    .filter(d -> d.getId().equals(item.getDetailId()))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment line not found in this request: " + item.getDetailId()));

            String imageKey = "image_" + item.getDetailId();
            MultipartFile imageFile = imageFiles != null ? imageFiles.get(imageKey) : null;
            if (imageFile != null && !imageFile.isEmpty()) {
                String imageUrl = cloudinaryService.uploadFile(imageFile, "borrow-returns");
                detail.setReturnImageUrl(imageUrl);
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
                if (total != detail.getRequestedQuantity()) {
                    throw new BadRequestException(
                            "Tổng quantity breakdown (" + total + ") phải bằng số lượng mượn ("
                                    + detail.getRequestedQuantity() + ") cho thiết bị: "
                                    + equipment.getName());
                }
                applyQuantityBreakdown(detail, breakdown);
            } else {
                // BY_SERIAL — cập nhật tình trạng từng SKU nếu caller cung cấp
                if (item.getSkuConditions() != null && !item.getSkuConditions().isEmpty()) {
                    Map<UUID, ItemCondition> conditionMap =
                            inventoryHelper.toSkuConditionMap(item.getSkuConditions());
                    inventoryHelper.applySkuConditionsToDetail(detail, conditionMap);
                }
            }
        }

        borrowRequest.setStatus(BorrowStatus.RETURNING);
        borrowRequest.setActualReturnDate(OffsetDateTime.now());

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Return submitted: requestId={}, requesterId={}", requestId, requesterId);
        borrowNotificationService.onReturnSubmitted(saved);
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers — borrow payload processing
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Validates borrow dates:
     * <ol>
     *   <li>{@code expectedBorrowDate} phải ở tương lai (không được trong quá khứ) — tránh
     *       scheduler pickup/email reminder fire ngay lập tức với đơn có ngày mượn đã qua.</li>
     *   <li>{@code expectedBorrowDate} phải trước {@code expectedReturnDate}.</li>
     * </ol>
     * Accepts the abstract payload so it works for both create and update.
     */
    private void validateBorrowDates(BorrowRequestPayload payload) {
        OffsetDateTime now = OffsetDateTime.now();
        if (payload.getExpectedBorrowDate().isBefore(now)) {
            throw new BadRequestException("Expected borrow date cannot be in the past.");
        }
        if (!payload.getExpectedBorrowDate().isBefore(payload.getExpectedReturnDate())) {
            throw new BadRequestException("Expected borrow date must be before expected return date.");
        }
    }

    /**
     * Processes each equipment line in the payload and attaches the resulting
     * {@link BorrowRequestDetail} records to the given {@link BorrowRequest}.
     */
    private void processBorrowItems(BorrowRequestPayload payload, BorrowRequest borrowRequest) {
        for (BorrowRequestLine item : payload.getItems()) {
            Equipment equipment = equipmentRepository.findById(item.getEquipmentId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found with id: " + item.getEquipmentId()));

            BorrowRequestDetail detail = BorrowRequestDetail.builder()
                    .borrowRequest(borrowRequest)
                    .equipment(equipment)
                    .requestedQuantity(item.getQuantity())
                    .build();

            if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
                processSerialItem(item, equipment, detail);
            } else {
                processQuantityItem(item, equipment);
            }

            borrowRequest.getDetails().add(detail);
        }
    }

    /**
     * Xử lý thiết bị quản lý theo số serial.
     *
     * <ul>
     *   <li>Nếu {@code selectedSkuIds} trống / null → hệ thống tự chọn N SKU AVAILABLE đầu tiên (FIFO).</li>
     *   <li>Nếu {@code selectedSkuIds} được cung cấp → validate đúng số lượng và tất cả đều AVAILABLE.</li>
     * </ul>
     * Dùng Pessimistic Write Lock để ngăn race condition.
     */
    private void processSerialItem(BorrowRequestLine item,
                                   Equipment equipment,
                                   BorrowRequestDetail detail) {

        List<UUID> selectedIds = item.getSelectedSkuIds() == null
                ? Collections.emptyList()
                : item.getSelectedSkuIds();

        List<EquipmentSku> lockedSkus;

        if (selectedIds.isEmpty()) {
            // Auto-select: pick the first `quantity` AVAILABLE SKUs (FIFO, pessimistic lock)
            lockedSkus = skuRepository.findTopNAvailableWithLock(
                    equipment.getId(),
                    SkuStatus.AVAILABLE,
                    PageRequest.of(0, item.getQuantity()));

            if (lockedSkus.size() < item.getQuantity()) {
                throw new ConflictException(
                        "Not enough available units for equipment: " + equipment.getName()
                                + ". Available: " + lockedSkus.size()
                                + ", requested: " + item.getQuantity() + ".");
            }
        } else {
            // Explicit selection: validate count matches requested quantity
            if (selectedIds.size() != item.getQuantity()) {
                throw new BadRequestException(
                        "Number of selected SKU IDs must exactly match requested quantity for: "
                                + equipment.getName()
                                + ". Expected " + item.getQuantity()
                                + ", got " + selectedIds.size() + ".");
            }

            lockedSkus = skuRepository.findByIdIn(selectedIds);

            boolean allAvailableAndPresent = lockedSkus.size() == selectedIds.size()
                    && lockedSkus.stream().allMatch(s -> s.getStatus() == SkuStatus.AVAILABLE);

            if (!allAvailableAndPresent) {
                throw new ConflictException("One or more selected items are no longer available.");
            }
        }

        for (EquipmentSku sku : lockedSkus) {
            sku.setStatus(SkuStatus.RESERVED);
            BorrowDetailSku detailSku = BorrowDetailSku.builder()
                    .borrowRequestDetail(detail)
                    .equipmentSku(sku)
                    .build();
            detail.getAssignedSkus().add(detailSku);
        }
        equipment.setAvailableQuantity(equipment.getAvailableQuantity() - lockedSkus.size());
    }

    /**
     * Xử lý thiết bị quản lý theo số lượng.
     * Không sinh SKU — chỉ trừ available_quantity; dirty-check của JPA tự persist.
     */
    private void processQuantityItem(BorrowRequestLine item, Equipment equipment) {
        if (equipment.getAvailableQuantity() < item.getQuantity()) {
            throw new ConflictException(
                    "Insufficient stock for equipment: " + equipment.getName()
                            + ". Available: " + equipment.getAvailableQuantity()
                            + ", requested: " + item.getQuantity() + ".");
        }
        equipment.setAvailableQuantity(equipment.getAvailableQuantity() - item.getQuantity());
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

    /**
     * Ghi đè toàn bộ quantityBreakdown của một dòng BY_QUANTITY.
     * Xoá rows cũ (orphanRemoval), thêm rows mới từ request.
     */
    private void applyQuantityBreakdown(BorrowRequestDetail detail,
                                        List<QuantityBreakdownRequest> breakdown) {
        inventoryHelper.replaceQuantityBreakdown(detail, breakdown);
    }
}
