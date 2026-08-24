package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "sale_tickets")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaleTicket extends BaseEntity {

    @Column(name = "ticket_code", nullable = false, unique = true, length = 40)
    private String ticketCode;

    @Column(nullable = false)
    private String title;

    @Column(length = 200)
    private String buyer;

    @Column(name = "sold_at")
    private OffsetDateTime soldAt;

    @Column(name = "total_sale_price", precision = 14, scale = 2)
    private BigDecimal totalSalePrice;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SaleTicketStatus status = SaleTicketStatus.OPEN;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
}
