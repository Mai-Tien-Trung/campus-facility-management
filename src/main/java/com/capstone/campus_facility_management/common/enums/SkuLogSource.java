package com.capstone.campus_facility_management.common.enums;

/**
 * Nguồn gốc gây ra thay đổi trạng thái SKU.
 * Lưu dưới dạng VARCHAR(30) trong DB — không dùng PostgreSQL enum để dễ mở rộng.
 */
public enum SkuLogSource {

    /** Admin nhập kho — SKU vừa tạo, from_status = NULL */
    STOCK_IMPORT,

    /** Admin gọi API #20: PUT /equipments/items/{itemId}/status */
    ADMIN_STATUS_UPDATE,

    /** Kiểm kê phát hiện mất — AVAILABLE → LOST */
    AUDIT_LOST,

    /** User tạo đơn mượn — AVAILABLE → RESERVED */
    BORROW_LOCK,

    /** Admin duyệt đơn mượn — RESERVED → BORROWED (team Borrow Request gọi) */
    BORROW_APPROVE,

    /** User trả đồ nguyên vẹn — BORROWED → AVAILABLE */
    BORROW_RETURN,

    /** User trả đồ bị hỏng — BORROWED → DAMAGED */
    BORROW_DAMAGED,

    /** Người mượn nộp trả (chờ admin xác nhận) — không đổi trạng thái SKU */
    BORROW_RETURN_SUBMITTED,

    /** Đơn bị hủy hoặc từ chối — RESERVED → AVAILABLE */
    BORROW_CANCEL,

    /** Bàn giao tài sản giữa hai người mượn — BORROWED → BORROWED (re-link) */
    ASSET_HANDOVER,

    /** Scheduler tự loại bỏ SKU hỏng quá hạn xử lý — DAMAGED → DISPOSED */
    AUTO_DISPOSED,

    /** Admin bắt đầu phiếu sửa chữa — DAMAGED → MAINTENANCE */
    REPAIR_STARTED,

    /** Admin ghi kết quả sửa xong — MAINTENANCE → AVAILABLE */
    REPAIR_RESOLVED,

    /** Admin ghi không sửa được — MAINTENANCE → FOR_SALE */
    REPAIR_UNREPAIRABLE,

    /** Hoàn tất bán/thanh lý — FOR_SALE → DISPOSED */
    LIQUIDATION_SOLD
}
