package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.CreateAuditRequest;
import com.capstone.campus_facility_management.dto.response.AuditResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentAudit;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentAuditRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EquipmentAuditService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentAuditServiceImpl implements EquipmentAuditService {

    private final EquipmentAuditRepository auditRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final UserRepository userRepository;
    private final EquipmentSkuLogService skuLogService;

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

    // ────────────────────────────────────────────────────────────────────────
    // API #24 — Tạo phiếu điều chỉnh số lượng (kiểm kê đột xuất)
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditResponse createAudit(CreateAuditRequest request) {
        // Delegate xuống overload với sessionId = null (kiểm kê đột xuất không có phiếu)
        return createAudit(request, null);
    }

    // ────────────────────────────────────────────────────────────────────────
    // Overload — dùng bởi AuditSessionService khi hoàn thành phiếu định kỳ
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditResponse createAudit(CreateAuditRequest request, UUID sessionId) {
        // 1. Lấy equipment với Pessimistic Lock để tránh race condition
        Equipment equipment = equipmentRepository.findByIdWithLock(request.getEquipmentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị với id: " + request.getEquipmentId()));

        int previousQty = equipment.getTotalQuantity();
        int newQty = request.getNewQty();
        int delta = newQty - previousQty;

        log.info("Audit: equipment={}, previousQty={}, newQty={}, delta={}, sessionId={}",
                equipment.getId(), previousQty, newQty, delta, sessionId);

        // 2. Xử lý theo managementType và delta
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            if (delta > 0) {
                // BY_SERIAL + delta > 0: không cho phép — phải dùng API /import
                throw new IllegalArgumentException(
                        "Thiết bị quản lý theo serial, vui lòng dùng API Import để thêm số lượng.");
            }
            if (delta < 0) {
                handleBySerialDecrease(equipment, delta, request.getLostSkuIds());
            }
            // delta = 0: chỉ ghi phiếu lịch sử, không thay đổi gì
        }
        // BY_QUANTITY + bất kỳ delta: chỉ cập nhật số lượng theo công thức

        // 3. Tính available_quantity mới
        int newAvailable = Math.max(0, Math.min(equipment.getAvailableQuantity() + delta, newQty));

        // 4. Cập nhật equipment
        equipment.setTotalQuantity(newQty);
        equipment.setAvailableQuantity(newAvailable);
        equipmentRepository.save(equipment);

        // 5. Lấy thông tin Admin đang đăng nhập từ SecurityContext
        UUID createdById = getCurrentUserId();

        // 6. Tạo phiếu audit — gắn sessionId nếu gọi từ phiếu kiểm kê định kỳ
        EquipmentAudit audit = EquipmentAudit.builder()
                .equipment(equipment)
                .previousQty(previousQty)
                .newQty(newQty)
                .reason(request.getReason())
                .createdBy(createdById)
                .sessionId(sessionId)   // null nếu kiểm kê đột xuất, UUID nếu từ phiếu định kỳ
                .build();

        EquipmentAudit saved = auditRepository.save(audit);
        log.info("Audit tạo thành công: auditId={}, sessionId={}", saved.getId(), sessionId);

        return toResponse(saved);
    }

    // ────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ────────────────────────────────────────────────────────────────────────

    /**
     * Xử lý trường hợp BY_SERIAL và số lượng giảm (delta < 0).
     * Validate lostSkuIds và chuyển các SKU đó sang LOST.
     */
    private void handleBySerialDecrease(Equipment equipment, int delta, List<UUID> lostSkuIds) {
        int requiredCount = Math.abs(delta);

        // Validate lostSkuIds phải được cung cấp
        if (lostSkuIds == null || lostSkuIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "Thiết bị quản lý theo mã SKU: phải chỉ định " + requiredCount + " SKU bị mất khi kiểm kê.");
        }

        // Validate số lượng SKU phải khớp với delta
        if (lostSkuIds.size() != requiredCount) {
            throw new IllegalArgumentException(
                    "Số lượng SKU không khớp: cần " + requiredCount + " SKU, nhận được " + lostSkuIds.size());
        }

        // Validate từng SKU: phải thuộc equipment này và đang AVAILABLE
        for (UUID skuId : lostSkuIds) {
            EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(skuId)
                    .orElseThrow(
                            () -> new ResourceNotFoundException("SKU không tồn tại hoặc thiết bị đã bị xóa: " + skuId));

            if (!sku.getEquipment().getId().equals(equipment.getId())) {
                throw new IllegalArgumentException("SKU " + skuId + " không thuộc thiết bị này.");
            }

            if (sku.getStatus() != SkuStatus.AVAILABLE) {
                throw new IllegalArgumentException(
                        "SKU " + sku.getSkuCode() + " đang ở trạng thái " + sku.getStatus()
                                + ". Chỉ được kiểm kê là mất khi SKU đang AVAILABLE.");
            }

            // Chuyển trạng thái AVAILABLE → LOST
            sku.setStatus(SkuStatus.LOST);
            skuRepository.save(sku);

            skuLogService.logStatusChange(
                    sku.getId(),
                    SkuStatus.AVAILABLE,
                    SkuStatus.LOST,
                    getCurrentUserId(),
                    SkuLogSource.AUDIT_LOST,
                    "Kiểm kê phát hiện mất"
            );

            log.info("SKU {} chuyển AVAILABLE → LOST (audit)", sku.getSkuCode());
        }
    }

    /**
     * Lấy UUID của Admin đang đăng nhập từ SecurityContext.
     */
    private UUID getCurrentUserId() {
        try {
            String email = SecurityContextHolder.getContext().getAuthentication().getName();
            return userRepository.findByEmail(email)
                    .map(User::getId)
                    .orElse(null);
        } catch (Exception e) {
            log.warn("Không thể lấy thông tin người dùng từ SecurityContext: {}", e.getMessage());
            return null;
        }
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
