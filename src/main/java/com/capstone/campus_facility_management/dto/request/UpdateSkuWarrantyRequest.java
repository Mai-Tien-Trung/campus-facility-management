package com.capstone.campus_facility_management.dto.request;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * Request cập nhật thông tin bảo hành cho 1 SKU.
 * Content-Type: application/json
 *
 * Partial update rules:
 *  - warrantyStartedAt != null  → cập nhật ngày bắt đầu bảo hành
 *  - warrantyExpiresAt != null  → cập nhật ngày hết hạn
 *  - contractNumber != null     → cập nhật số hợp đồng (chuỗi rỗng "" = xóa)
 *  - field null / không gửi    → giữ nguyên giá trị cũ
 */
@Data
public class UpdateSkuWarrantyRequest {

    /**
     * Ngày bắt đầu bảo hành (ngày mua hàng).
     * null = giữ nguyên ngày cũ.
     */
    private OffsetDateTime warrantyStartedAt;

    /**
     * Ngày hết hạn bảo hành mới.
     * null = giữ nguyên ngày cũ.
     */
    private OffsetDateTime warrantyExpiresAt;

    /**
     * Số hợp đồng mua bán — lưu ở cấp lô (import_batches).
     * null = giữ nguyên; "" (chuỗi rỗng) = xóa số hợp đồng.
     */
    private String contractNumber;
}
