package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.AuditScope;
import com.capstone.campus_facility_management.common.enums.AuditSessionStatus;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditSessionResponse {

    private UUID id;
    private String name;
    private String notes;
    private AuditScope scope;
    private AuditSessionStatus status;

    private String createdByName;
    private String cancelledByName;
    private OffsetDateTime createdAt;
    private OffsetDateTime completedAt;
    private OffsetDateTime cancelledAt;

    // ── Progress counters ─────────────────────────────────────────────────────

    /** Tổng số items trong phiếu (cả BY_SERIAL và BY_QUANTITY) */
    private long totalItems;

    /** Số items đã xác nhận tìm thấy (is_found = true, bao gồm cả autoConfirmed) */
    private long foundItems;

    /**
     * Số BY_SERIAL items THỰC SỰ chưa quét:
     * {@code (is_found IS NULL OR is_found = false) AND is_auto_confirmed = false}.
     * Đây là số Admin cần xử lý — dùng cho progress bar trên UI.
     */
    private long pendingItems;

    /**
     * Số items hệ thống tự xác nhận (SKU đang BORROWED/RESERVED).
     * is_auto_confirmed = true. Admin không cần quét các item này.
     */
    private long autoConfirmedItems;
}
