package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.mapper.BorrowRequestMapper;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.IBorrowRequestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowRequestServiceImpl implements IBorrowRequestService {
    @Autowired
    private BorrowRequestRepository borrowRequestRepository;
    @Autowired
    private BorrowRequestDetailRepository borrowRequestDetailRepository;
    @Autowired
    private EquipmentRepository equipmentRepository;
    @Autowired
    private EquipmentSkuRepository skuRepository;
    @Autowired
    private BorrowRequestMapper borrowRequestMapper;
    @Autowired
    private UserRepository userRepository;

    // ─────────────────────────────────────────────────────────────────────────
    // Tạo đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse createBorrowRequest(BorrowCreateRequest request, UUID requesterId) {

        // ── Step 1: Validate dates ────────────────────────────────────────────
        if (!request.getExpectedBorrowDate().isBefore(request.getExpectedReturnDate())) {
            throw new BadRequestException("Expected borrow date must be before expected return date.");
        }

        // ── Step 2: Tạo master record ─────────────────────────────────────────
        BorrowRequest borrowRequest = BorrowRequest.builder()
                .requesterId(requesterId)
                .status(BorrowStatus.PENDING)
                .eventPurpose(request.getEventPurpose())
                .expectedBorrowDate(request.getExpectedBorrowDate())
                .expectedReturnDate(request.getExpectedReturnDate())
                .build();

        // ── Step 3 & 4: Xử lý từng dòng thiết bị ─────────────────────────────
        for (BorrowCreateRequest.BorrowCreateRequestLine item : request.getItems()) {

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

        // ── Step 5: Persist & return ──────────────────────────────────────────
        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Borrow request created: id={}, requester={}, items={}",
                saved.getId(), requesterId, saved.getDetails().size());
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Lấy danh sách đơn mượn của user hiện tại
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

    // ─────────────────────────────────────────────────────────────────────────
    // Cập nhật đơn mượn (chỉ khi PENDING)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public BorrowResponse updateBorrowRequest(UUID id, BorrowUpdateRequest request, UUID requesterId) {

        BorrowRequest borrowRequest = findOwnedPendingRequest(id, requesterId);

        if (!request.getExpectedBorrowDate().isBefore(request.getExpectedReturnDate())) {
            throw new BadRequestException("Expected borrow date must be before expected return date.");
        }

        // Giải phóng toàn bộ inventory của đơn cũ trước khi xử lý lại
        releaseInventory(borrowRequest);
        borrowRequest.getDetails().clear();

        // Cập nhật thông tin chính
        borrowRequest.setEventPurpose(request.getEventPurpose());
        borrowRequest.setExpectedBorrowDate(request.getExpectedBorrowDate());
        borrowRequest.setExpectedReturnDate(request.getExpectedReturnDate());

        // Xử lý lại từng dòng thiết bị mới
        for (BorrowCreateRequest.BorrowCreateRequestLine item : request.getItems()) {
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

        BorrowRequest saved = borrowRequestRepository.save(borrowRequest);
        log.info("Borrow request updated: id={}, requester={}", saved.getId(), requesterId);
        return borrowRequestMapper.toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Huỷ đơn mượn (chỉ khi PENDING)
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void cancelBorrowRequest(UUID id, UUID requesterId) {
        BorrowRequest borrowRequest = findOwnedPendingRequest(id, requesterId);
        releaseInventory(borrowRequest);
        borrowRequest.setStatus(BorrowStatus.CANCELLED);
        borrowRequestRepository.save(borrowRequest);
        log.info("Borrow request cancelled: id={}, requester={}", id, requesterId);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Lịch sử mượn của user
    // ─────────────────────────────────────────────────────────────────────────

    private static final List<BorrowStatus> HISTORY_STATUSES = List.of(
            BorrowStatus.APPROVED,
            BorrowStatus.BORROWED,
            BorrowStatus.RETURNING,
            BorrowStatus.RETURNED,
            BorrowStatus.REJECTED
    );

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getBorrowHistory(UUID requesterId, Pageable pageable) {
        return borrowRequestRepository
                .findHistoryByRequesterId(requesterId, HISTORY_STATUSES, pageable)
                .map(borrowRequestMapper::toResponse);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin — lấy tất cả đơn mượn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowResponse> getAllBorrowRequests(BorrowStatus status, String keyword, Pageable pageable) {

        List<UUID> requesterIds = null;

        // Nếu có keyword: tìm user theo tên hoặc email rồi lấy ID của họ
        if (keyword != null && !keyword.isBlank()) {
            String like = keyword.trim().toLowerCase();
            requesterIds = userRepository.findAll().stream()
                    .filter(u -> (u.getFullName() != null && u.getFullName().toLowerCase().contains(like))
                            || u.getEmail().toLowerCase().contains(like))
                    .map(User::getId)
                    .toList();

            // Không có user nào khớp → trả về Page rỗng ngay
            if (requesterIds.isEmpty()) {
                return Page.empty(pageable);
            }
        }

        Page<BorrowRequest> page = borrowRequestRepository.findAllForAdmin(status, requesterIds, pageable);

        // Build user map để gắn tên / email vào response
        List<UUID> ids = page.getContent().stream()
                .map(BorrowRequest::getRequesterId)
                .distinct()
                .toList();
        java.util.Map<UUID, User> userMap = userRepository.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(User::getId, u -> u));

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

        BorrowRequestDetail detail = borrowRequest.getDetails().stream()
                .filter(d -> d.getId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment line not found in this request: " + detailId));

        // Xác nhận dòng này; hủy disapprove nếu trước đó đã từ chối
        detail.setConfirmedByAdmin(true);
        detail.setDisapprovedByAdmin(false);
        detail.setDisapproveNote(null);
        borrowRequestDetailRepository.save(detail);

        resolveRequestStatus(borrowRequest);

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

        BorrowRequestDetail detail = borrowRequest.getDetails().stream()
                .filter(d -> d.getId().equals(detailId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment line not found in this request: " + detailId));

        // Từ chối dòng này; hủy confirmed nếu trước đó đã xác nhận
        detail.setDisapprovedByAdmin(true);
        detail.setConfirmedByAdmin(false);
        detail.setDisapproveNote(request.getNote().trim());
        borrowRequestDetailRepository.save(detail);

        resolveRequestStatus(borrowRequest);

        return borrowRequestMapper.toResponse(borrowRequest);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers — BY_SERIAL / BY_QUANTITY
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Xử lý thiết bị quản lý theo số serial.
     * Người dùng phải chọn đích danh từng SKU; hệ thống lock và chuyển RESERVED.
     */
    private void processSerialItem(BorrowCreateRequest.BorrowCreateRequestLine item,
                                   Equipment equipment,
                                   BorrowRequestDetail detail) {

        List<UUID> selectedIds = item.getSelectedSkuIds() == null
                ? Collections.emptyList()
                : item.getSelectedSkuIds();

        if (selectedIds.size() != item.getQuantity()) {
            throw new BadRequestException(
                    "Number of selected SKU IDs must exactly match requested quantity for: "
                            + equipment.getName()
                            + ". Expected " + item.getQuantity()
                            + ", got " + selectedIds.size() + ".");
        }

        // Pessimistic Write Lock — ngăn race condition khi 2 request đồng thời
        List<EquipmentSku> lockedSkus = skuRepository.findByIdIn(selectedIds);

        boolean allAvailableAndPresent = lockedSkus.size() == selectedIds.size()
                && lockedSkus.stream().allMatch(s -> s.getStatus() == SkuStatus.AVAILABLE);

        if (!allAvailableAndPresent) {
            throw new ConflictException("One or more selected items are no longer available.");
        }

        for (EquipmentSku sku : lockedSkus) {
            sku.setStatus(SkuStatus.RESERVED);

            BorrowDetailSku detailSku = BorrowDetailSku.builder()
                    .borrowRequestDetail(detail)
                    .equipmentSku(sku)
                    .build();
            detail.getAssignedSkus().add(detailSku);
        }
    }

    /**
     * Xử lý thiết bị quản lý theo số lượng.
     * Không sinh SKU — chỉ trừ available_quantity; dirty-check của JPA tự persist.
     */
    private void processQuantityItem(BorrowCreateRequest.BorrowCreateRequestLine item,
                                     Equipment equipment) {

        if (equipment.getAvailableQuantity() < item.getQuantity()) {
            throw new ConflictException(
                    "Insufficient stock for equipment: " + equipment.getName()
                            + ". Available: " + equipment.getAvailableQuantity()
                            + ", requested: " + item.getQuantity() + ".");
        }

        equipment.setAvailableQuantity(equipment.getAvailableQuantity() - item.getQuantity());
    }

    /**
     * Tìm đơn mượn theo id, kiểm tra chủ sở hữu và trạng thái PENDING.
     * Dùng chung cho update và cancel.
     */
    private BorrowRequest findOwnedPendingRequest(UUID id, UUID requesterId) {
        BorrowRequest request = borrowRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow request not found: " + id));

        if (!request.getRequesterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + id);
        }

        if (request.getStatus() != BorrowStatus.PENDING) {
            throw new BadRequestException(
                    "Only PENDING requests can be modified. Current status: " + request.getStatus());
        }
        return request;
    }

    /**
     * Giải phóng toàn bộ inventory của một đơn mượn:
     * - BY_SERIAL: chuyển SKU từ RESERVED → AVAILABLE
     * - BY_QUANTITY: cộng lại available_quantity cho thiết bị
     */
    private void releaseInventory(BorrowRequest borrowRequest) {
        for (BorrowRequestDetail detail : borrowRequest.getDetails()) {
            releaseDetailInventory(detail);
        }
    }

    /**
     * Giải phóng inventory của một dòng thiết bị duy nhất.
     */
    private void releaseDetailInventory(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
                EquipmentSku sku = detailSku.getEquipmentSku();
                if (sku != null && sku.getStatus() == SkuStatus.RESERVED) {
                    sku.setStatus(SkuStatus.AVAILABLE);
                }
            }
        } else {
            equipment.setAvailableQuantity(
                    equipment.getAvailableQuantity() + detail.getRequestedQuantity());
        }
    }

    /**
     * Kiểm tra sau mỗi lần admin confirm / disapprove một dòng:
     *   - Nếu chưa đủ tất cả dòng có quyết định → không làm gì.
     *   - Tất cả có quyết định AND ít nhất 1 confirmed  → APPROVED.
     *   - Tất cả có quyết định AND tất cả disapproved   → REJECTED
     *       + giải phóng inventory của toàn bộ đơn.
     *   - Mix (có confirmed + có disapproved)           → APPROVED
     *       + giải phóng inventory của các dòng disapproved.
     */
    private void resolveRequestStatus(BorrowRequest borrowRequest) {
        List<BorrowRequestDetail> details = borrowRequest.getDetails();

        boolean allDecided = details.stream()
                .allMatch(d -> d.isConfirmedByAdmin() || d.isDisapprovedByAdmin());

        if (!allDecided) {
            return;
        }

        boolean anyConfirmed = details.stream().anyMatch(BorrowRequestDetail::isConfirmedByAdmin);
        boolean allDisapproved = details.stream().allMatch(BorrowRequestDetail::isDisapprovedByAdmin);

        if (allDisapproved) {
            // Tất cả bị từ chối → REJECTED + giải phóng toàn bộ inventory
            borrowRequest.setStatus(BorrowStatus.REJECTED);
            releaseInventory(borrowRequest);
            borrowRequestRepository.save(borrowRequest);
            log.info("All items disapproved — borrow request REJECTED: id={}", borrowRequest.getId());
        } else if (anyConfirmed) {
            // Ít nhất 1 xác nhận → APPROVED; giải phóng inventory các dòng bị từ chối
            borrowRequest.setStatus(BorrowStatus.APPROVED);
            details.stream()
                    .filter(BorrowRequestDetail::isDisapprovedByAdmin)
                    .forEach(this::releaseDetailInventory);
            borrowRequestRepository.save(borrowRequest);
            log.info("Request APPROVED (some items may be disapproved): id={}", borrowRequest.getId());
        }
    }
}
