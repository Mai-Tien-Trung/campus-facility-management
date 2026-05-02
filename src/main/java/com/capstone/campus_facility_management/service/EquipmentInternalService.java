package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.SkuStatus;

import java.util.UUID;

/**
 * Internal service — dành cho team Borrow Request gọi vào.
 * KHÔNG expose qua HTTP API. Chỉ là Java method call nội bộ.
 *
 * Exception contract (team Borrow phải catch):
 *   - InsufficientStockException : kho không đủ hàng
 *   - InvalidSkuTransitionException : fromStatus không hợp lệ
 *   - ResourceNotFoundException : equipmentId / skuId không tồn tại
 */
public interface EquipmentInternalService {

    /**
     * Kiểm tra kho còn đủ để cho mượn không.
     * Team Borrow gọi trước khi cho phép User gửi đơn.
     *
     * @return true nếu available_quantity >= quantity
     */
    boolean hasEnoughStock(UUID equipmentId, int quantity);

    /**
     * Giữ chỗ (Lock-in) khi User TẠO đơn mượn.
     * → Giảm available_quantity đi X
     * → [BY_SERIAL] Chuyển X mã SKU: AVAILABLE → RESERVED
     *
     * @throws InsufficientStockException nếu không đủ hàng
     * @throws ResourceNotFoundException  nếu equipmentId không tồn tại
     */
    void lockEquipmentStock(UUID equipmentId, int quantity);

    /**
     * Hoàn trả về kho.
     * Dùng cho 2 trường hợp (caller truyền đúng fromStatus):
     *   - Đơn bị từ chối   → fromStatus = RESERVED
     *   - Đồ trả nguyên vẹn → fromStatus = BORROWED
     *
     * → Tăng available_quantity lên X
     * → [BY_SERIAL] Chuyển X mã SKU: fromStatus → AVAILABLE
     *
     * @throws InvalidSkuTransitionException nếu fromStatus không phải RESERVED hoặc BORROWED
     * @throws ResourceNotFoundException     nếu equipmentId không tồn tại
     */
    void returnEquipmentStock(UUID equipmentId, int quantity, SkuStatus fromStatus);

    /**
     * Ghi nhận đồ trả về bị hỏng — dành cho BY_QUANTITY.
     * available_quantity KHÔNG tăng (đồ hỏng, không dùng được).
     *
     * @throws ResourceNotFoundException nếu equipmentId không tồn tại
     */
    void reportDamagedOnReturn(UUID equipmentId, int quantity);

    /**
     * Ghi nhận đồ trả về bị hỏng — dành cho BY_SERIAL.
     * Chuyển SKU cụ thể: BORROWED → DAMAGED.
     * available_quantity KHÔNG tăng (đồ hỏng, không dùng được).
     *
     * @throws ResourceNotFoundException nếu equipmentId hoặc skuId không tồn tại
     */
    void reportDamagedOnReturn(UUID equipmentId, UUID skuId);
}
