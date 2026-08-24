package com.capstone.campus_facility_management.common.enums;

/**
 * Trạng thái vòng đời của phiếu sửa chữa ({@code repair_tickets}).
 */
public enum RepairTicketStatus {

    /** Phiếu vừa tạo / đang chọn thiết bị hỏng — cho phép thêm/xóa item */
    OPEN,

    /** Đã bắt đầu sửa chữa — admin ghi kết quả từng dòng */
    IN_REPAIR,

    /** Tất cả dòng đã có kết quả REPAIRED hoặc UNREPAIRABLE */
    CLOSED
}
