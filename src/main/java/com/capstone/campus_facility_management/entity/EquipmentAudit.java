package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Phiếu kiểm kê — immutable record, chỉ tạo không sửa.
 * KHÔNG extend BaseEntity vì bảng equipment_audits không có cột updated_at.
 */
@Entity
@Table(name = "equipment_audits")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    /**
     * Giá trị total_quantity TRƯỚC khi điều chỉnh.
     * Luôn là total_quantity, KHÔNG phải available_quantity.
     */
    @Column(name = "previous_qty", nullable = false)
    private int previousQty;

    /**
     * Giá trị total_quantity MỚI sau khi Admin đếm thực tế.
     * Luôn là total_quantity, KHÔNG phải available_quantity.
     */
    @Column(name = "new_qty", nullable = false)
    private int newQty;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String reason;

    /**
     * Admin thực hiện kiểm kê — lấy từ SecurityContext, không nhận từ request body.
     * Dùng UUID thô để tránh circular dependency với User entity.
     */
    @Column(name = "created_by")
    private UUID createdBy;

    /**
     * FK → audit_sessions.id — NULL nếu tạo qua kiểm kê đột xuất (POST /audits).
     * NOT NULL nếu tạo từ phiếu định kỳ (POST /audit-sessions/{id}/complete).
     * Cho phép truy vết: record này thuộc phiếu kiểm kê nào.
     */
    @Column(name = "session_id")
    private UUID sessionId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
