package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

@Entity
@Table(name = "import_batches")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ImportBatch extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Column(name = "batch_code", nullable = false, length = 50)
    private String batchCode;

    @Column(nullable = false)
    private int quantity;

    /**
     * Số lượng còn dùng được trong lô cho thiết bị BY_QUANTITY.
     * Với BY_SERIAL, giá trị này vẫn được khởi tạo theo quantity nhưng không thay
     * thế trạng thái SKU.
     */
    @Column(name = "usable_quantity", nullable = false)
    private int usableQuantity;

    /**
     * Số lượng đã xác nhận mất sau kiểm kê cho thiết bị BY_QUANTITY.
     */
    @Column(name = "lost_quantity", nullable = false)
    @Builder.Default
    private int lostQuantity = 0;

    @Column(name = "warranty_expires_at")
    private OffsetDateTime warrantyExpiresAt;

    /**
     * Ngày bắt đầu bảo hành của lô — ngày mua hàng.
     * Mặc định = ngày tạo lô (createdAt). Admin có thể sửa.
     */
    @Column(name = "warranty_started_at")
    private OffsetDateTime warrantyStartedAt;

    /**
     * Số hợp đồng mua bán của lô hàng — thay thế PDF bảo hành.
     * Nullable — không bắt buộc.
     */
    @Column(name = "contract_number", length = 100)
    private String contractNumber;

    @Column(length = 200)
    private String supplier;

    @Column(columnDefinition = "TEXT")
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imported_by")
    private User importedBy;
}
