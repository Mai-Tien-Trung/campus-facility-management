package com.capstone.campus_facility_management.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditSessionItemResponse {

    private UUID id;
    private UUID equipmentId;
    private String equipmentName;
    private UUID batchId;
    private String batchCode;

    // ── BY_SERIAL fields ──────────────────────────────────────────────────────

    /** NULL với BY_QUANTITY item */
    private UUID skuId;
    private String skuCode;
    private Boolean isFound;

    /**
     * Giữ nguyên JSON key {@code isAutoConfirmed} cho frontend.
     * Nếu không khai báo tường minh, Jackson coi getter boolean
     * {@code isAutoConfirmed()} là property {@code autoConfirmed}.
     */
    @Getter(AccessLevel.NONE)
    private boolean isAutoConfirmed;

    @JsonProperty("isAutoConfirmed")
    public boolean isAutoConfirmed() {
        return isAutoConfirmed;
    }

    /**
     * Chỉ có nghĩa với BY_SERIAL item ({@code skuId != null}).
     * {@code true} khi Admin quét barcode trúng SKU đang BORROWED —
     * FE hiển thị toast nhẹ nhàng: "Thiết bị này đang được mượn, đã tự động xác nhận ✓".
     * Với BY_QUANTITY item ({@code skuId = null}), field này luôn = {@code false} — FE nên ignore.
     */
    private boolean alreadyConfirmed;

    // ── BY_QUANTITY fields ────────────────────────────────────────────────────

    private Integer systemQuantity;
    private Integer countedQuantity;

    /**
     * {@code countedQuantity - systemQuantity}.
     * Tính tại runtime, không lưu DB.
     * NULL nếu {@code countedQuantity} chưa nhập.
     */
    private Integer delta;

    private OffsetDateTime updatedAt;
}
