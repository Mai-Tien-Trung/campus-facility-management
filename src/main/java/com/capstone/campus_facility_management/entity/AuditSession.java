package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.AuditScope;
import com.capstone.campus_facility_management.common.enums.AuditSessionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Phiếu kiểm kê định kỳ — Admin tạo để kiểm nhiều thiết bị trong 1 lần.
 *
 * <p>Vòng đời: {@code IN_PROGRESS → COMPLETED} hoặc {@code IN_PROGRESS → CANCELLED}.</p>
 *
 * <p>KHÔNG extend BaseEntity vì bảng {@code audit_sessions} không có cột
 * {@code updated_at} — phiếu chỉ tạo và đóng, không sửa.</p>
 */
@Entity
@Table(name = "audit_sessions")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /**
     * Phạm vi kiểm kê: ALL | BY_SERIAL | BY_QUANTITY.
     * Xác định thiết bị nào được pre-populate vào {@code audit_session_items}.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuditScope scope;

    /**
     * Trạng thái phiếu: IN_PROGRESS | COMPLETED | CANCELLED.
     * Chỉ thay đổi 1 lần khi Admin complete hoặc cancel.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private AuditSessionStatus status = AuditSessionStatus.IN_PROGRESS;

    /**
     * Admin tạo phiếu — lấy từ SecurityContext, không nhận từ request body.
     * Dùng UUID thô để tránh circular dependency.
     */
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * NULL khi phiếu còn IN_PROGRESS.
     * Được set khi Admin gọi POST /audit-sessions/{id}/complete.
     */
    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    /**
     * NULL nếu phiếu chưa bị hủy.
     * Được set khi Admin gọi POST /audit-sessions/{id}/cancel.
     */
    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    /**
     * Admin hủy phiếu. NULL nếu phiếu chưa bị hủy hoặc không resolve được user.
     */
    @Column(name = "cancelled_by")
    private UUID cancelledBy;
}
