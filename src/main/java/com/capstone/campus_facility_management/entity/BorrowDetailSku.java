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

    /** Tình trạng người mượn báo cáo; {@link #returnCondition} là giá trị admin xác nhận. */
    @Enumerated(EnumType.STRING)
    @Column(name = "lecturer_return_condition", length = 15)
    private ItemCondition lecturerReturnCondition;

    /** User included this SKU in a return batch awaiting admin confirm. */
    @Column(name = "return_submitted_at")
    private OffsetDateTime returnSubmittedAt;

    /** Admin confirmed return of this SKU; inventory released. */
    @Builder.Default
    @Column(name = "return_confirmed_by_admin", nullable = false)
    private boolean returnConfirmedByAdmin = false;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
}
