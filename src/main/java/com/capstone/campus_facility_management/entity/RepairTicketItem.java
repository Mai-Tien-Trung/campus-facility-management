package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.RepairLineStatus;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "repair_ticket_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RepairTicketItem extends BaseEntity {

    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @Column(name = "equipment_id", nullable = false, updatable = false)
    private UUID equipmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "management_type", nullable = false, length = 15, updatable = false)
    private ManagementType managementType;

    @Column(name = "sku_id", updatable = false)
    private UUID skuId;

    @Column(name = "sku_code", length = 50, updatable = false)
    private String skuCode;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private int quantity = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "line_status", nullable = false, length = 20)
    @Builder.Default
    private RepairLineStatus lineStatus = RepairLineStatus.PENDING;

    @Column(name = "repair_note", columnDefinition = "TEXT")
    private String repairNote;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;
}
