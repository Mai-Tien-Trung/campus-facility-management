package com.capstone.campus_facility_management.common.enums;

/**
 * Trạng thái xử lý của một dòng trên phiếu sửa chữa.
 */
public enum RepairLineStatus {

    /** Vừa thêm vào phiếu OPEN */
    PENDING,

    /** Phiếu đã bắt đầu sửa chữa — chờ admin ghi kết quả */
    IN_REPAIR,

    /** Sửa xong — SKU về AVAILABLE */
    REPAIRED,

    /** Không sửa được — SKU chuyển FOR_SALE */
    UNREPAIRABLE
}
