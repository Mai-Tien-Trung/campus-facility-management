package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.response.SkuLogResponse;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.EquipmentSkuLog;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowDetailSkuRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuLogRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentSkuLogServiceImpl implements EquipmentSkuLogService {

    private final EquipmentSkuLogRepository skuLogRepository;
    private final EquipmentSkuRepository    skuRepository;
    private final EquipmentRepository       equipmentRepository;
    private final UserRepository            userRepository;
    private final BorrowDetailSkuRepository borrowDetailSkuRepository;

    /** Source nào liên quan đến mượn đồ — dùng để quyết định resolve borrowerName */
    private static final Set<SkuLogSource> BORROW_SOURCES = EnumSet.of(
            SkuLogSource.BORROW_LOCK,
            SkuLogSource.BORROW_APPROVE,
            SkuLogSource.BORROW_RETURN,
            SkuLogSource.BORROW_DAMAGED,
            SkuLogSource.BORROW_CANCEL
    );

    // ─────────────────────────────────────────────────────────────────────────
    // logStatusChange — ghi log trong cùng transaction cha (REQUIRED)
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * Chạy trong transaction cha (REQUIRED — default).
     *
     * REQUIRES_NEW bị loại bỏ vì gây FK violation:
     *   tx B (REQUIRES_NEW) commit trước tx A → equipment_sku_logs.sku_id trỏ vào
     *   một SKU chưa tồn tại trong equipment_skus (tx A chưa commit) → PostgreSQL
     *   reject foreign key constraint ngay tại bước commit của tx B.
     *
     * Với REQUIRED: log được ghi cùng transaction với SKU → cùng commit một lần,
     * FK constraint luôn thỏa mãn. Nếu tx cha rollback, log cũng rollback — đúng
     * semantic vì log chỉ có giá trị khi SKU thực sự được tạo/thay đổi thành công.
     */
    @Override
    @Transactional
    public void logStatusChange(EquipmentSku sku,
                                SkuStatus from,
                                SkuStatus to,
                                UUID changedBy,
                                SkuLogSource source,
                                String notes) {
        EquipmentSkuLog entry = EquipmentSkuLog.builder()
                .sku(sku)
                .fromStatus(from)
                .toStatus(to)
                .changedBy(changedBy)
                .source(source)
                .notes(notes)
                .build();

        skuLogRepository.save(entry);
        log.debug("SKU log: [{}] {} → {} ({})", sku.getSkuCode(), from, to, source);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // API #25 — Lịch sử 1 SKU
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<SkuLogResponse> getLogsBySku(UUID skuId) {
        // Validate SKU tồn tại
        if (!skuRepository.existsById(skuId)) {
            throw new ResourceNotFoundException("SKU not found: " + skuId);
        }
        return skuLogRepository.findBySkuId(skuId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // API #26 — Lịch sử toàn bộ SKU của 1 thiết bị
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<SkuLogResponse> getLogsByEquipment(UUID equipmentId) {
        // Validate equipment tồn tại và chưa bị soft delete
        equipmentRepository.findById(equipmentId)
                .filter(e -> e.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + equipmentId));

        return skuLogRepository.findByEquipmentId(equipmentId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helper — map entity → DTO
    // ─────────────────────────────────────────────────────────────────────────
    private SkuLogResponse toResponse(EquipmentSkuLog log) {
        // Resolve changedByName từ UUID Admin
        String changedByName = null;
        if (log.getChangedBy() != null) {
            changedByName = userRepository.findById(log.getChangedBy())
                    .map(u -> u.getFullName())
                    .orElse(null);
        }

        // Resolve borrowerName từ borrow_items → borrow_request_lines → borrow_requests → users
        // Chỉ thực hiện khi source liên quan đến mượn đồ
        String borrowerName = null;
        if (BORROW_SOURCES.contains(log.getSource())) {
            borrowerName = resolveBorrowerName(log.getSku().getId());
        }

        return SkuLogResponse.builder()
                .id(log.getId())
                .skuId(log.getSku().getId())
                .skuCode(log.getSku().getSkuCode())
                .fromStatus(log.getFromStatus())
                .toStatus(log.getToStatus())
                .source(log.getSource())
                .changedByName(changedByName)
                .borrowerName(borrowerName)
                .notes(log.getNotes())
                .createdAt(log.getCreatedAt())
                .build();
    }

    /**
     * Tìm tên người mượn qua JOIN:
     * borrow_items (sku_id) → borrow_request_lines → borrow_requests → users
     *
     * Trả null nếu borrow_items chưa có data (team Borrow chưa xong)
     * hoặc không tìm được user — graceful degradation.
     */
    private String resolveBorrowerName(UUID skuId) {
        try {
            return borrowDetailSkuRepository.findAll().stream()
                    .filter(bds -> bds.getEquipmentSku().getId().equals(skuId))
                    .findFirst()
                    .map(bds -> {
                        UUID requesterId = bds.getBorrowRequestDetail()
                                .getBorrowRequest()
                                .getRequesterId();
                        return userRepository.findById(requesterId)
                                .map(u -> u.getFullName())
                                .orElse(null);
                    })
                    .orElse(null);
        } catch (Exception e) {
            // Team Borrow chưa xong hoặc bảng rỗng → không crash, trả null
            log.debug("borrowerName not resolved for sku {}: {}", skuId, e.getMessage());
            return null;
        }
    }
}