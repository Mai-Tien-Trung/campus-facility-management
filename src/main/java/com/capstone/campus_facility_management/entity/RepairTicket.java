package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Phiếu sửa chữa — Admin tạo phiếu rỗng rồi gắn các SKU DAMAGED vào.
 *
 * <p>MVP: status chỉ {@link RepairTicketStatus#OPEN}. Không đổi SkuStatus khi thêm/xóa item.</p>
 */
@Entity
@Table(name = "repair_tickets")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RepairTicket extends BaseEntity {

    @Column(name = "ticket_code", nullable = false, unique = true, length = 40)
    private String ticketCode;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private RepairTicketStatus status = RepairTicketStatus.OPEN;

    /** Admin tạo phiếu — UUID thô từ JWT, tránh join User. */
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
}
