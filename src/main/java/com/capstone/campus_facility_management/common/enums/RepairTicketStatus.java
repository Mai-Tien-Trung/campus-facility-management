package com.capstone.campus_facility_management.common.enums;

/**
 * Trạng thái vòng đời của phiếu sửa chữa ({@code repair_tickets}).
 *
 * <p>MVP chỉ hỗ trợ {@link #OPEN}. Các trạng thái IN_REPAIR / CLOSED sẽ bổ sung sau.</p>
 */
public enum RepairTicketStatus {

    /** Phiếu vừa tạo / đang chọn thiết bị hỏng — cho phép thêm/xóa item */
    OPEN
}
