package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.InsufficientStockException;
import com.capstone.campus_facility_management.exception.InvalidSkuTransitionException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.service.EquipmentInternalService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentInternalServiceImpl implements EquipmentInternalService {

    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final EquipmentSkuLogService skuLogService;

    // ─────────────────────────────────────────────────────────────────────────
    // hasEnoughStock — kiểm tra kho trước khi cho User tạo đơn
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public boolean hasEnoughStock(UUID equipmentId, int quantity) {
        Equipment equipment = findOrThrow(equipmentId);
        return equipment.getAvailableQuantity() >= quantity;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // lockEquipmentStock — giữ chỗ khi User TẠO đơn mượn
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void lockEquipmentStock(UUID equipmentId, int quantity) {
        // Pessimistic Lock — tránh race condition khi nhiều đơn cùng lúc
        Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found with id: " + equipmentId));

        if (equipment.getAvailableQuantity() < quantity) {
            throw new InsufficientStockException(
                    "Không đủ hàng: cần " + quantity + ", còn " + equipment.getAvailableQuantity());
        }

        // Giảm available_quantity
        equipment.setAvailableQuantity(equipment.getAvailableQuantity() - quantity);
        equipmentRepository.save(equipment);

        // [BY_SERIAL] Chuyển X SKU: AVAILABLE → RESERVED (FIFO)
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            List<EquipmentSku> skusToLock = skuRepository.findTopNByEquipmentIdAndStatus(
                    equipmentId, SkuStatus.AVAILABLE, PageRequest.of(0, quantity));

            if (skusToLock.size() < quantity) {
                throw new InsufficientStockException(
                        "Không đủ SKU AVAILABLE: cần " + quantity + ", có " + skusToLock.size());
            }

            skusToLock.forEach(sku -> {
                sku.setStatus(SkuStatus.RESERVED);
                skuRepository.save(sku);

                skuLogService.logStatusChange(
                        sku,
                        SkuStatus.AVAILABLE,
                        SkuStatus.RESERVED,
                        null,
                        SkuLogSource.BORROW_LOCK,
                        "Hệ thống khóa đồ cho đơn mượn"
                );
            });
            log.info("Locked {} SKUs AVAILABLE→RESERVED for equipment [{}]", quantity, equipmentId);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // returnEquipmentStock — hoàn trả khi đơn bị từ chối hoặc đồ trả nguyên vẹn
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void returnEquipmentStock(UUID equipmentId, int quantity, SkuStatus fromStatus) {
        if (fromStatus != SkuStatus.RESERVED && fromStatus != SkuStatus.BORROWED) {
            throw new InvalidSkuTransitionException(
                    "fromStatus chỉ chấp nhận RESERVED hoặc BORROWED, nhận được: " + fromStatus);
        }

        Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found with id: " + equipmentId));

        // Tăng available_quantity
        equipment.setAvailableQuantity(equipment.getAvailableQuantity() + quantity);
        equipmentRepository.save(equipment);

        // [BY_SERIAL] Chuyển X SKU: fromStatus → AVAILABLE
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            List<EquipmentSku> skusToReturn = skuRepository.findTopNByEquipmentIdAndStatus(
                    equipmentId, fromStatus, PageRequest.of(0, quantity));

            skusToReturn.forEach(sku -> {
                sku.setStatus(SkuStatus.AVAILABLE);
                skuRepository.save(sku);

                SkuLogSource source = (fromStatus == SkuStatus.RESERVED) ? SkuLogSource.BORROW_CANCEL : SkuLogSource.BORROW_RETURN;
                String note = (fromStatus == SkuStatus.RESERVED) ? "Hủy/từ chối đơn mượn" : "Người dùng trả lại nguyên vẹn";

                skuLogService.logStatusChange(
                        sku,
                        fromStatus,
                        SkuStatus.AVAILABLE,
                        null,
                        source,
                        note
                );
            });
            log.info("Returned {} SKUs {}→AVAILABLE for equipment [{}]", quantity, fromStatus, equipmentId);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // reportDamagedOnReturn (BY_QUANTITY) — đồ trả bị hỏng, không tăng available
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void reportDamagedOnReturn(UUID equipmentId, int quantity) {
        // Validate equipment tồn tại (không cần lock vì không đổi available_quantity)
        findOrThrow(equipmentId);
        // BY_QUANTITY: không có SKU riêng lẻ → chỉ ghi nhận, không thay đổi gì thêm
        // available_quantity KHÔNG tăng — đồ hỏng không thể dùng lại
        log.info("Reported {} damaged units for BY_QUANTITY equipment [{}]", quantity, equipmentId);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // reportDamagedOnReturn (BY_SERIAL) — chuyển SKU cụ thể BORROWED → DAMAGED
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void reportDamagedOnReturn(UUID equipmentId, UUID skuId) {
        findOrThrow(equipmentId);

        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(skuId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + skuId));

        if (!sku.getEquipment().getId().equals(equipmentId)) {
            throw new IllegalArgumentException("SKU " + skuId + " không thuộc equipment " + equipmentId);
        }

        if (sku.getStatus() != SkuStatus.BORROWED) {
            throw new InvalidSkuTransitionException(
                    "SKU " + sku.getSkuCode() + " phải đang BORROWED để báo hỏng, hiện tại: " + sku.getStatus());
        }

        // BORROWED → DAMAGED, available_quantity KHÔNG tăng
        sku.setStatus(SkuStatus.DAMAGED);
        sku.setDamagedAt(OffsetDateTime.now());
        sku.setDisposedAt(null);
        skuRepository.save(sku);

        skuLogService.logStatusChange(
                sku,
                SkuStatus.BORROWED,
                SkuStatus.DAMAGED,
                null,
                SkuLogSource.BORROW_DAMAGED,
                "Người dùng trả lại đồ bị hỏng"
        );
        log.info("SKU {} BORROWED→DAMAGED (damaged on return)", sku.getSkuCode());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helper
    // ─────────────────────────────────────────────────────────────────────────
    private Equipment findOrThrow(UUID equipmentId) {
        return equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found with id: " + equipmentId));
    }
}
