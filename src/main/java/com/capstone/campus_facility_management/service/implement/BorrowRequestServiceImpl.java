package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;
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
import com.capstone.campus_facility_management.service.IBorrowRequestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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
    private  BorrowRequestRepository borrowRequestRepository;
   @Autowired
    private  EquipmentRepository equipmentRepository;
    @Autowired
    private  EquipmentSkuRepository skuRepository;
    @Autowired
    private  BorrowRequestMapper borrowRequestMapper;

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
}
