package com.capstone.campus_facility_management.common.enums;

/**
 * Trạng thái vòng đời của một phiếu kiểm kê định kỳ ({@code audit_sessions}).
 *
 * <pre>
 *   IN_PROGRESS → COMPLETED
 *   IN_PROGRESS → CANCELLED
 * </pre>
 *
 * <ul>
 *   <li>{@link #IN_PROGRESS} — Phiếu đang mở, Admin đang thực hiện kiểm kê.
 *       Cho phép: quét barcode (A4), nhập số lượng (A5).</li>
 *   <li>{@link #COMPLETED}   — Phiếu đã đóng, bất biến (immutable).
 *       Không còn cho phép chỉnh sửa. Kho đã được cập nhật.</li>
 *   <li>{@link #CANCELLED}   — Phiếu bị hủy khi đang làm dở.
 *       Không cập nhật kho, không còn cho phép scan/import/complete.</li>
 * </ul>
 */
public enum AuditSessionStatus {

    /** Phiếu đang mở — Admin chưa hoàn thành kiểm kê */
    IN_PROGRESS,

    /** Phiếu đã đóng — kho đã được cập nhật, không còn chỉnh sửa được */
    COMPLETED,

    /** Phiếu đã hủy — không cập nhật kho, giữ lại để truy vết */
    CANCELLED
}
