package com.capstone.campus_facility_management.common.enums;

/**
 * Xác định cách hệ thống theo dõi số lượng tồn kho của một thiết bị.
 *
 * <ul>
 *   <li>{@link #BY_SERIAL} — Mỗi đơn vị vật lý được gán 1 mã SKU riêng (QR code).
 *       Dùng cho thiết bị giá trị cao: TV, máy chiếu, micro...</li>
 *   <li>{@link #BY_QUANTITY} — Chỉ theo dõi tổng số lượng, không sinh mã QR.
 *       Dùng cho vật dụng tiêu hao: khăn, ly, khay, ghế...</li>
 * </ul>
 *
 * <p><b>Lưu ý:</b> Không được thay đổi management_type sau khi đã nhập kho
 * (đã có SKU trong bảng equipment_skus).</p>
 */
public enum ManagementType {

    /** Quản lý từng mã QR cá thể — sinh SKU khi nhập kho */
    BY_SERIAL,

    /** Quản lý theo tổng số lượng — không sinh SKU */
    BY_QUANTITY
}
