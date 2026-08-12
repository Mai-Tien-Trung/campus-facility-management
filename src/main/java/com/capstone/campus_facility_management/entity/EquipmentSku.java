package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "equipment_skus")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentSku extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Column(name = "sku_code", nullable = false, unique = true, length = 50)
    private String skuCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SkuStatus status;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /**
     * Ngày hết hạn bảo hành của từng cá thể SKU.
     * Mỗi đợt mua có thể có ngày bảo hành khác nhau dù cùng model.
     * Nullable — thiết bị không có bảo hành hoặc chưa cập nhật.
     */
    @Column(name = "warranty_expires_at")
    private OffsetDateTime warrantyExpiresAt;

    /**
     * Ngày bắt đầu bảo hành (ngày mua hàng).
     * Mặc định = ngày tạo lô nhập kho. Admin có thể sửa lại sau.
     */
    @Column(name = "warranty_started_at")
    private OffsetDateTime warrantyStartedAt;

    /**
     * Thời điểm SKU bắt đầu được ghi nhận là DAMAGED.
     * Dùng để scheduler tự loại khỏi tài sản hoạt động sau ngưỡng cấu hình.
     */
    @Column(name = "damaged_at")
    private OffsetDateTime damagedAt;

    /**
     * Thời điểm SKU được loại khỏi tài sản hoạt động.
     * Không xóa dữ liệu để vẫn giữ lịch sử nhập kho, mượn, kiểm kê, bảo hành.
     */
    @Column(name = "disposed_at")
    private OffsetDateTime disposedAt;

    /**
     * Admin thực hiện thay đổi gần nhất (FK → users.id).
     * Dùng UUID thô thay vì @ManyToOne User để tránh circular dependency
     * và giảm overhead join không cần thiết.
     */
    @Column(name = "updated_by")
    private UUID updatedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id")
    private ImportBatch batch;
}
