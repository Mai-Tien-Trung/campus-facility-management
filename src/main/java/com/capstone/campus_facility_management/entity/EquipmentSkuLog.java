package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lịch sử chuyển trạng thái của từng mã SKU (BY_SERIAL).
 * Append-only log — không bao giờ UPDATE hay DELETE.
 *
 * KHÔNG extend BaseEntity vì bảng equipment_sku_logs không có cột updated_at.
 */
@Entity
@Table(name = "equipment_sku_logs")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentSkuLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    /** SKU bị thay đổi trạng thái */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_id", nullable = false)
    private EquipmentSku sku;

    /**
     * Trạng thái trước khi thay đổi.
     * NULL khi SKU mới được tạo lần đầu (source = STOCK_IMPORT).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 15)
    private SkuStatus fromStatus;

    /** Trạng thái sau khi thay đổi */
    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 15, nullable = false)
    private SkuStatus toStatus;

    /**
     * Admin thực hiện hành động.
     * NULL với BORROW_* (hệ thống tự động, không có Admin cụ thể).
     */
    @Column(name = "changed_by")
    private UUID changedBy;

    /**
     * Nguồn gốc thay đổi — lưu dưới dạng String để dễ mở rộng.
     * Xem enum SkuLogSource để biết các giá trị hợp lệ.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 30, nullable = false)
    private SkuLogSource source;

    /** Ghi chú tùy chọn — lý do đổi trạng thái */
    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
