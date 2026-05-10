package com.capstone.campus_facility_management.common.enums;

/**
 * Trạng thái vòng đời của một phiếu kiểm kê định kỳ ({@code audit_sessions}).
 *
 * <pre>
 *   IN_PROGRESS → COMPLETED
 * </pre>
 *
 * <ul>
 *   <li>{@link #IN_PROGRESS} — Phiếu đang mở, Admin đang thực hiện kiểm kê.
 *       Cho phép: quét barcode (A4), nhập số lượng (A5).</li>
 *   <li>{@link #COMPLETED}   — Phiếu đã đóng, bất biến (immutable).
 *       Không còn cho phép chỉnh sửa. Kho đã được cập nhật.</li>
 * </ul>
 *
 * <p><b>Lưu ý:</b> Không có trạng thái CANCELLED — nếu muốn huỷ, Admin bỏ phiếu
 * mà không submit. Phiếu IN_PROGRESS không ảnh hưởng tới kho cho đến khi COMPLETED.</p>
 */
public enum AuditSessionStatus {

    /** Phiếu đang mở — Admin chưa hoàn thành kiểm kê */
    IN_PROGRESS,

    /** Phiếu đã đóng — kho đã được cập nhật, không còn chỉnh sửa được */
    COMPLETED
}
