package com.capstone.campus_facility_management.common.enums;

/**
 * Phạm vi kiểm kê của một phiếu AuditSession.
 *
 * <ul>
 *   <li>{@link #ALL}         — Kiểm toàn bộ thiết bị trong kho (cả BY_SERIAL và BY_QUANTITY)</li>
 *   <li>{@link #BY_SERIAL}   — Chỉ kiểm các thiết bị quản lý theo số serial (từng đơn vị)</li>
 *   <li>{@link #BY_QUANTITY} — Chỉ kiểm các thiết bị quản lý theo số lượng tổng</li>
 * </ul>
 *
 * <p>Scope được dùng khi tạo phiếu ({@code POST /audit-sessions}) để lọc thiết bị
 * đưa vào pre-populate danh sách {@code audit_session_items}.</p>
 */
public enum AuditScope {

    /** Kiểm toàn bộ — bao gồm cả BY_SERIAL và BY_QUANTITY */
    ALL,

    /** Chỉ kiểm thiết bị BY_SERIAL — quét barcode từng đơn vị */
    BY_SERIAL,

    /** Chỉ kiểm thiết bị BY_QUANTITY — nhập số đếm thực tế */
    BY_QUANTITY
}
