package com.capstone.campus_facility_management.dto.request;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * Request cập nhật thông tin bảo hành cho 1 SKU.
 * Gửi kèm multipart/form-data — file PDF truyền qua @RequestParam("file") riêng.
 *
 * Partial update rules:
 *  - warrantyExpiresAt != null → cập nhật ngày hết hạn
 *  - file != null              → upload PDF mới, xóa file cũ trên Cloudinary
 *  - deletePdf = true          → xóa PDF hiện tại (set null + xóa Cloudinary), bỏ qua file nếu có
 *  - field null / không gửi   → giữ nguyên giá trị cũ
 */
@Data
public class UpdateSkuWarrantyRequest {

    /**
     * Ngày hết hạn bảo hành mới.
     * null = giữ nguyên ngày cũ.
     */
    private OffsetDateTime warrantyExpiresAt;

    /**
     * true = xóa file PDF bảo hành hiện tại (set null + xóa khỏi Cloudinary).
     * Ưu tiên cao hơn nếu đồng thời gửi file mới (server sẽ xóa trước, không upload).
     */
    private boolean deletePdf = false;
}
