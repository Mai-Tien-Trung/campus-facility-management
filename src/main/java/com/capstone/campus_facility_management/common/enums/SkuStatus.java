package com.capstone.campus_facility_management.common.enums;

/**
 * Trạng thái của một đơn vị thiết bị vật lý (equipment_skus).
 * Chỉ áp dụng cho thiết bị có management_type = BY_SERIAL.
 *
 * <h3>Matrix chuyển trạng thái — Warehouse Module (bạn phụ trách):</h3>
 * <pre>
 *   AVAILABLE   → MAINTENANCE  (Admin ghi nhận đi sửa        → available_quantity - 1)
 *   MAINTENANCE → AVAILABLE    (Admin xác nhận sửa xong      → available_quantity + 1)
 *   MAINTENANCE → DAMAGED      (Sửa không được, hỏng hẳn     → không đổi available)
 *   MAINTENANCE → LOST         (Mang đi sửa rồi mất          → không đổi available)
 *   AVAILABLE   → DAMAGED      (Admin xác nhận hỏng hẳn      → available_quantity - 1)
 *   AVAILABLE   → LOST         (Admin xác nhận mất            → available_quantity - 1)
 *   DAMAGED     → AVAILABLE    (Sửa được, đưa lại vào kho    → available_quantity + 1)
 *   DAMAGED     → MAINTENANCE  (Bắt đầu phiếu sửa chữa       → không đổi available)
 *   MAINTENANCE → FOR_SALE     (Không sửa được, chờ thanh lý  → không đổi available)
 *   LOST        → AVAILABLE    (Tìm lại được                  → available_quantity + 1)
 * </pre>
 *
 * <h3>Matrix chuyển trạng thái — Borrow Module (team khác phụ trách):</h3>
 * <pre>
 *   AVAILABLE   → RESERVED     (lockEquipmentStock()   khi User tạo đơn)
 *   RESERVED    → BORROWED     (Team Borrow tự xử lý   khi Admin duyệt)
 *   RESERVED    → AVAILABLE    (returnEquipmentStock()  khi Admin từ chối)
 *   BORROWED    → AVAILABLE    (returnEquipmentStock()  khi trả nguyên vẹn)
 *   BORROWED    → DAMAGED      (reportDamagedOnReturn() khi trả bị hỏng)
 * </pre>
 *
 * <p><b>Lưu ý:</b> API {@code PUT /items/{id}/status} chỉ cho phép các transition
 * trong matrix Warehouse. Nếu Admin cố chuyển trạng thái ngoài matrix → 400 Bad Request.</p>
 */
public enum SkuStatus {

    /** Trong kho, sẵn sàng cho mượn */
    AVAILABLE,

    /** Đã lock-in (đặt chỗ), chờ Admin duyệt đơn mượn */
    RESERVED,

    /** Đang được mượn */
    BORROWED,

    /** Đang gửi sửa chữa */
    MAINTENANCE,

    /** Hỏng hẳn, không còn sử dụng được */
    DAMAGED,

    /** Đã mất, không tìm thấy */
    LOST,

    /** Đã loại bỏ/thanh lý khỏi tài sản hoạt động nhưng vẫn giữ lịch sử */
    DISPOSED,

    /** Không sửa được — chờ bán/thanh lý (phiếu sửa chữa) */
    FOR_SALE
}
