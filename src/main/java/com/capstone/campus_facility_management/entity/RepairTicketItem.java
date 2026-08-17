package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/**
 * Dòng thiết bị trên phiếu sửa chữa.
 * <ul>
 *   <li>{@link ManagementType#BY_SERIAL}: {@code skuId}/{@code skuCode} bắt buộc, {@code quantity = 1}</li>
 *   <li>{@link ManagementType#BY_QUANTITY}: không có SKU, {@code quantity >= 1}</li>
 * </ul>
 */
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

    /** NULL với BY_QUANTITY. */
    @Column(name = "sku_id", updatable = false)
    private UUID skuId;

    /** Cache mã SKU — NULL với BY_QUANTITY. */
    @Column(name = "sku_code", length = 50, updatable = false)
    private String skuCode;

    /** Luôn 1 với BY_SERIAL; số lượng với BY_QUANTITY. */
    @Column(nullable = false, updatable = false)
    @Builder.Default
    private int quantity = 1;
}
