package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.response.AuditResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentAudit;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentAuditRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EquipmentAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EquipmentAuditServiceImpl implements EquipmentAuditService {

    private final EquipmentAuditRepository auditRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;

    // ────────────────────────────────────────────────────────────────────────
    // API #22 — Toàn bộ lịch sử phiếu kiểm kê
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public Page<AuditResponse> getAllAudits(Pageable pageable) {
        // Strip sort khỏi Pageable — ordering đã được xử lý trong @Query
        // Tránh conflict khi client gửi sort parameter không hợp lệ
        PageRequest unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return auditRepository.findAllOrderByCreatedAtDesc(unsorted)
                .map(this::toResponse);
    }

    // ────────────────────────────────────────────────────────────────────────
    // API #23 — Lịch sử kiểm kê của 1 thiết bị
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<AuditResponse> getAuditsByEquipment(UUID equipmentId) {
        // Validate equipment tồn tại
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .filter(e -> e.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị với id: " + equipmentId));

        return auditRepository.findByEquipmentIdOrderByCreatedAtDesc(equipment.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Mapping EquipmentAudit → AuditResponse.
     * createdByName: lookup tên Admin từ UUID.
     * delta: tính tại runtime, không lưu DB.
     */
    private AuditResponse toResponse(EquipmentAudit audit) {
        String createdByName = null;
        if (audit.getCreatedBy() != null) {
            createdByName = userRepository.findById(audit.getCreatedBy())
                    .map(u -> u.getFullName() != null ? u.getFullName() : u.getEmail())
                    .orElse("Unknown");
        }

        return AuditResponse.builder()
                .id(audit.getId())
                .equipmentId(audit.getEquipment().getId())
                .equipmentName(audit.getEquipment().getName())
                .previousQty(audit.getPreviousQty())
                .newQty(audit.getNewQty())
                .delta(audit.getNewQty() - audit.getPreviousQty())
                .reason(audit.getReason())
                .createdByName(createdByName)
                .createdAt(audit.getCreatedAt())
                .build();
    }
}
