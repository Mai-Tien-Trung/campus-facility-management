package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.Data;
import lombok.experimental.SuperBuilder;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Response dành cho Public API (#11, #12).
 * Không bao gồm deletedAt — người dùng thường không cần biết thiết bị đã bị xóa.
 * Không bao gồm danh sách SKU — xem API #19 riêng.
 */
@Data
@SuperBuilder
public class EquipmentResponse {

    private UUID id;
    private String name;
    private String description;

    /** null nếu chưa upload ảnh — không bao giờ trả chuỗi rỗng */
    private String imageUrl;

    /** null nếu equipment chưa được gán category */
    private CategoryResponse category;

    /** null nếu equipment chưa được gán brand */
    private BrandResponse brand;

    private ManagementType managementType;
    private int totalQuantity;
    private int availableQuantity;
    /** BY_QUANTITY: đơn vị chờ bán/thanh lý */
    private int forSaleQuantity;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    /**
     * Thời điểm kiểm kê gần nhất — {@code MAX(created_at)} từ {@code equipment_audits}.
     * {@code null} nếu thiết bị chưa từng được kiểm kê (đột xuất hoặc định kỳ).
     */
    private OffsetDateTime lastAuditedAt;

    /**
     * Số lượng còn khả dụng trong khung thời gian mượn được request.
     * Chỉ có giá trị khi gọi API /availability với borrowDate + returnDate.
     * {@code null} khi gọi API danh sách thường (không có filter thời gian).
     */
    private Integer remainingInWindow;
}
