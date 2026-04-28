package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "equipment_skus")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentSku extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Column(name = "sku_code", nullable = false, unique = true, length = 50)
    private String skuCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SkuStatus status;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /**
     * Admin thực hiện thay đổi gần nhất (FK → users.id).
     * Dùng UUID thô thay vì @ManyToOne User để tránh circular dependency
     * và giảm overhead join không cần thiết.
     */
    @Column(name = "updated_by")
    private UUID updatedBy;
}
