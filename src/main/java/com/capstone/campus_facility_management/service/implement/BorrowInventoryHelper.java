package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.returnEquipments.QuantityBreakdownRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.SkuConditionRequest;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Shared inventory and status-resolution helpers used by both
 * {@link BorrowUserServiceImpl} (user return flow) and
 * {@link BorrowAdminServiceImpl} (admin confirm/disapprove/confirm-return flows).
 *
 * All methods rely on the caller's existing {@code @Transactional} context.
 * JPA dirty-checking handles entity persistence; only explicit saves
 * (e.g., in {@link #resolveRequestStatus}) go through the repository.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowInventoryHelper {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;

    @PersistenceContext
    private EntityManager entityManager;

    // ─────────────────────────────────────────────────────────────────────────
    // Inventory reservation — gọi khi admin confirm một dòng thiết bị
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Lock tồn kho vật lý khi admin xác nhận (confirm) một dòng thiết bị trong đơn PENDING.
     * Đây là thời điểm DUY NHẤT inventory bị trừ — không trừ ở DRAFT hay PENDING.
     *
     * <ul>
     *   <li>BY_SERIAL: chọn N SKU AVAILABLE (FIFO, pessimistic lock) → RESERVED; availableQuantity -= N</li>
     *   <li>BY_QUANTITY: trừ availableQuantity (pessimistic lock trên equipment row)</li>
     * </ul>
     *
     * @throws ConflictException nếu không đủ thiết bị khả dụng tại thời điểm confirm
     */
    /**
     * Đồng bộ {@code availableQuantity} với tổng dòng đã confirm còn hiệu lực.
     * Sửa lệch kho do disapprove sau confirm trước khi có bước release đúng.
     */
    public void reconcileAvailableQuantity(Equipment equipment) {
        if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
            return;
        }
        int activeLocked = borrowRequestDetailRepository.sumActiveConfirmedQuantity(equipment.getId());
        int expectedAvailable = Math.max(0, equipment.getTotalQuantity() - activeLocked);
        if (equipment.getAvailableQuantity() != expectedAvailable) {
            log.warn("Reconciling BY_QUANTITY available: equipment={}, {} -> {} (activeLocked={})",
                    equipment.getId(), equipment.getAvailableQuantity(), expectedAvailable, activeLocked);
            equipment.setAvailableQuantity(expectedAvailable);
            equipmentRepository.save(equipment);
        }
    }

    public void reserveDetailInventoryOnConfirm(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        int qty = detail.getRequestedQuantity();

        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            List<EquipmentSku> locked = skuRepository.findTopNAvailableWithLock(
                    equipment.getId(), SkuStatus.AVAILABLE, PageRequest.of(0, qty));

            if (locked.size() < qty) {
                throw new ConflictException(
                        "Không đủ thiết bị khả dụng: " + equipment.getName()
                                + ". Còn: " + locked.size() + ", cần: " + qty
                                + ". Vui lòng từ chối dòng này.");
            }

            for (EquipmentSku sku : locked) {
                sku.setStatus(SkuStatus.RESERVED);
                detail.getAssignedSkus().add(
                        BorrowDetailSku.builder()
                                .borrowRequestDetail(detail)
                                .equipmentSku(sku)
                                .build());
            }
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() - locked.size());
            log.info("BY_SERIAL confirmed: equipment={}, reserved={}", equipment.getId(), locked.size());

        } else {
            // BY_QUANTITY — pessimistic lock để tránh race condition
            Equipment locked = equipmentRepository.findByIdWithLock(equipment.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found: " + equipment.getId()));

            if (locked.getAvailableQuantity() < qty) {
                throw new ConflictException(
                        "Không đủ số lượng: " + equipment.getName()
                                + ". Còn: " + locked.getAvailableQuantity() + ", cần: " + qty
                                + ". Vui lòng từ chối dòng này.");
            }
            locked.setAvailableQuantity(locked.getAvailableQuantity() - qty);
            log.info("BY_QUANTITY confirmed: equipment={}, deducted={}, remaining={}",
                    equipment.getId(), qty, locked.getAvailableQuantity());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Inventory release
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Giải phóng toàn bộ inventory của một đơn mượn.
     * - BY_SERIAL: chuyển SKU từ RESERVED → AVAILABLE
     * - BY_QUANTITY: cộng lại available_quantity cho thiết bị
     */
    public void releaseInventory(BorrowRequest borrowRequest) {
        for (BorrowRequestDetail detail : borrowRequest.getDetails()) {
            releaseDetailInventory(detail);
        }
    }

    /**
     * Giải phóng inventory chỉ các dòng đã được admin duyệt.
     * Dùng khi NOT_COLLECTED — tránh cộng lại tồn kho cho dòng đã disapproved (đã release khi APPROVED).
     */
    public void releaseConfirmedLinesInventory(BorrowRequest borrowRequest) {
        borrowRequest.getDetails().stream()
                .filter(BorrowRequestDetail::isConfirmedByAdmin)
                .forEach(this::releaseDetailInventory);
    }

    /**
     * Giải phóng inventory của một dòng thiết bị duy nhất.
     * Chỉ hoàn lại kho vật lý nếu dòng này đã từng bị lock (admin đã confirm).
     *
     * <ul>
     *   <li>BY_SERIAL: chỉ release SKU đang ở trạng thái RESERVED → AVAILABLE</li>
     *   <li>BY_QUANTITY: chỉ cộng lại availableQuantity nếu {@code confirmedByAdmin = true}
     *       (vì inventory chỉ bị trừ khi admin confirm)</li>
     * </ul>
     */
    public void releaseDetailInventory(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            int released = 0;
            for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
                EquipmentSku sku = detailSku.getEquipmentSku();
                if (sku != null && sku.getStatus() == SkuStatus.RESERVED) {
                    sku.setStatus(SkuStatus.AVAILABLE);
                    released++;
                }
            }
            if (released > 0) {
                equipment.setAvailableQuantity(equipment.getAvailableQuantity() + released);
            }
        } else {
            // BY_QUANTITY: chỉ hoàn lại nếu admin đã confirm (tức là inventory đã bị trừ thật).
            // Disapproved lines chưa bao giờ bị trừ → không cộng lại.
            if (detail.isConfirmedByAdmin()) {
                equipment.setAvailableQuantity(
                        equipment.getAvailableQuantity() + detail.getRequestedQuantity());
            }
        }
    }

    /**
     * Giải phóng inventory khi admin xác nhận trả (confirm-return).
     *
     * <ul>
     *   <li>BY_SERIAL: chuyển từng SKU về AVAILABLE / DAMAGED / LOST tuỳ returnCondition.
     *       Chỉ SKU trả về AVAILABLE mới tăng availableQuantity.</li>
     *   <li>BY_QUANTITY: chỉ tăng availableQuantity khi tình trạng là GOOD (hoặc chưa ghi nhận).
     *       DAMAGED → không tăng (đồ không dùng được). LOST → không tăng (đồ đã mất).</li>
     * </ul>
     */
    public void releaseReturnedDetailInventory(BorrowRequestDetail detail) {
        Equipment equipment = detail.getEquipment();
        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            int restored = 0;
            for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
                EquipmentSku sku = detailSku.getEquipmentSku();
                if (sku == null) continue;
                ItemCondition cond = detailSku.getReturnCondition();
                if (cond == ItemCondition.DAMAGED) {
                    sku.setStatus(SkuStatus.DAMAGED);
                } else if (cond == ItemCondition.LOST) {
                    sku.setStatus(SkuStatus.LOST);
                } else {
                    sku.setStatus(SkuStatus.AVAILABLE);
                    restored++;
                }
            }
            if (restored > 0) {
                equipment.setAvailableQuantity(equipment.getAvailableQuantity() + restored);
            }
        } else {
            // BY_QUANTITY: chỉ hoàn tồn kho theo số lượng GOOD trong breakdown.
            // DAMAGED / LOST → không tăng availableQuantity (đồ không còn dùng được).
            int goodQty = detail.getQuantityBreakdown().stream()
                    .filter(b -> b.getCondition() == ItemCondition.GOOD)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
            if (goodQty > 0) {
                equipment.setAvailableQuantity(equipment.getAvailableQuantity() + goodQty);
            }
            int damagedQty = detail.getQuantityBreakdown().stream()
                    .filter(b -> b.getCondition() == ItemCondition.DAMAGED)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
            int lostQty = detail.getQuantityBreakdown().stream()
                    .filter(b -> b.getCondition() == ItemCondition.LOST)
                    .mapToInt(BorrowReturnQuantityBreakdown::getQuantity)
                    .sum();
            log.info("BY_QUANTITY confirm-return: equipment={}, good={}, damaged={}, lost={}, availableRestored={}",
                    equipment.getId(), goodQty, damagedQty, lostQty, goodQty);
        }
    }

    /**
     * Chuyển trạng thái SKU từ RESERVED → BORROWED khi admin bàn giao.
     * Chỉ xử lý các dòng đã được duyệt (confirmedByAdmin = true) và
     * chỉ áp dụng cho thiết bị BY_SERIAL.
     */
    public void markSkusBorrowed(BorrowRequest borrowRequest) {
        for (BorrowRequestDetail detail : borrowRequest.getDetails()) {
            if (!detail.isConfirmedByAdmin()) continue;
            Equipment equipment = detail.getEquipment();
            if (equipment.getManagementType() != ManagementType.BY_SERIAL) continue;
            for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
                EquipmentSku sku = detailSku.getEquipmentSku();
                if (sku != null && sku.getStatus() == SkuStatus.RESERVED) {
                    sku.setStatus(SkuStatus.BORROWED);
                }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Status resolution
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Kiểm tra sau mỗi lần admin confirm / disapprove một dòng:
     *   - Nếu chưa đủ tất cả dòng có quyết định → không làm gì.
     *   - Tất cả có quyết định AND tất cả disapproved   → REJECTED + giải phóng toàn bộ inventory.
     *   - Tất cả có quyết định AND ít nhất 1 confirmed  → APPROVED
     *       + giải phóng inventory của các dòng disapproved.
     */
    public void resolveRequestStatus(BorrowRequest borrowRequest) {
        List<BorrowRequestDetail> details = borrowRequest.getDetails();

        boolean allDecided = details.stream()
                .allMatch(d -> d.isConfirmedByAdmin() || d.isDisapprovedByAdmin());

        if (!allDecided) {
            return;
        }

        BorrowStatus previous = borrowRequest.getStatus();
        boolean anyConfirmed = details.stream().anyMatch(BorrowRequestDetail::isConfirmedByAdmin);
        boolean allDisapproved = details.stream().allMatch(BorrowRequestDetail::isDisapprovedByAdmin);

        if (allDisapproved) {
            borrowRequest.setStatus(BorrowStatus.REJECTED);
            releaseInventory(borrowRequest);
            borrowRequestRepository.save(borrowRequest);
            log.info("All items disapproved — borrow request REJECTED: id={}", borrowRequest.getId());
            borrowNotificationService.onRequestResolved(borrowRequest, previous);
        } else if (anyConfirmed) {
            borrowRequest.setStatus(BorrowStatus.APPROVED);
            details.stream()
                    .filter(BorrowRequestDetail::isDisapprovedByAdmin)
                    .forEach(this::releaseDetailInventory);
            borrowRequestRepository.save(borrowRequest);
            log.info("Request APPROVED (some items may be disapproved): id={}", borrowRequest.getId());
            borrowNotificationService.onRequestResolved(borrowRequest, previous);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SKU condition mapping
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Converts a list of {@link SkuConditionRequest} into a lookup map keyed by SKU ID.
     * Used by both the user return flow and the admin confirm-return flow.
     */
    public Map<UUID, ItemCondition> toSkuConditionMap(List<SkuConditionRequest> skuConditions) {
        return skuConditions.stream()
                .collect(Collectors.toMap(SkuConditionRequest::getSkuId, SkuConditionRequest::getCondition));
    }

    /**
     * Applies a SKU → condition map to the assigned SKUs of a detail line.
     * Only SKUs present in the map are updated; others remain unchanged.
     */
    public void applySkuConditionsToDetail(BorrowRequestDetail detail, Map<UUID, ItemCondition> conditionMap) {
        for (BorrowDetailSku detailSku : detail.getAssignedSkus()) {
            UUID skuId = detailSku.getEquipmentSku() != null
                    ? detailSku.getEquipmentSku().getId() : null;
            if (skuId != null && conditionMap.containsKey(skuId)) {
                detailSku.setReturnCondition(conditionMap.get(skuId));
            }
        }
    }

    /**
     * Ghi đè toàn bộ quantityBreakdown của một dòng BY_QUANTITY.
     * Flush trước khi insert để tránh vi phạm unique (line_id, condition) khi Hibernate
     * chưa kịp DELETE các row orphan sau clear().
     */
    public void replaceQuantityBreakdown(BorrowRequestDetail detail,
                                         List<QuantityBreakdownRequest> breakdown) {
        detail.getQuantityBreakdown().clear();
        entityManager.flush();
        for (QuantityBreakdownRequest b : breakdown) {
            detail.getQuantityBreakdown().add(
                    BorrowReturnQuantityBreakdown.builder()
                            .borrowRequestDetail(detail)
                            .condition(b.getCondition())
                            .quantity(b.getQuantity())
                            .build());
        }
    }
}
