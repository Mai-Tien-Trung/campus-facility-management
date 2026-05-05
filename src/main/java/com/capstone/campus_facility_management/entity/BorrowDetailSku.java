package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;

@Entity
@Table(name = "borrow_items")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowDetailSku extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_request_detail_id", nullable = false)
    private BorrowRequestDetail borrowRequestDetail;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_id", nullable = false)
    private EquipmentSku equipmentSku;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_condition", length = 15)
    private ItemCondition returnCondition;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
}
