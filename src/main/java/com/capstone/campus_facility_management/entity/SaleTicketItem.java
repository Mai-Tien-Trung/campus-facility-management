package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "sale_ticket_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaleTicketItem extends BaseEntity {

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

    @Column(name = "line_sale_price", precision = 14, scale = 2)
    private BigDecimal lineSalePrice;
}
