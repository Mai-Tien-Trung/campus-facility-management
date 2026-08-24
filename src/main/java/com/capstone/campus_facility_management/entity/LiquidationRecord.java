package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "liquidation_records")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LiquidationRecord extends BaseEntity {

    @Column(name = "sale_ticket_id", nullable = false, updatable = false)
    private UUID saleTicketId;

    @Column(name = "sale_ticket_item_id", nullable = false, updatable = false)
    private UUID saleTicketItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "management_type", nullable = false, length = 15, updatable = false)
    private ManagementType managementType;

    @Column(name = "equipment_id", nullable = false, updatable = false)
    private UUID equipmentId;

    @Column(name = "sku_id", updatable = false)
    private UUID skuId;

    @Column(name = "sku_code", length = 50, updatable = false)
    private String skuCode;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "sale_price", precision = 14, scale = 2, updatable = false)
    private BigDecimal salePrice;

    @Column(length = 200, updatable = false)
    private String buyer;

    @Column(name = "sold_at", nullable = false, updatable = false)
    private OffsetDateTime soldAt;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String notes;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
}
