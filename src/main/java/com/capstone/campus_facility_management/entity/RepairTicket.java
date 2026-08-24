package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.common.enums.RepairVendorType;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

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
    private RepairTicketPriority priority = RepairTicketPriority.NORMAL;

    @Column(length = 300)
    private String location;

    @Column(name = "expected_start_at")
    private OffsetDateTime expectedStartAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "vendor_type", nullable = false, length = 20)
    @Builder.Default
    private RepairVendorType vendorType = RepairVendorType.INTERNAL;

    @Column(name = "vendor_name", length = 200)
    private String vendorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private RepairTicketStatus status = RepairTicketStatus.OPEN;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
}
