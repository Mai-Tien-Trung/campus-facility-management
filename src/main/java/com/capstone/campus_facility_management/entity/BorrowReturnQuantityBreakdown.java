package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

/**
 * Phân bổ số lượng theo tình trạng khi trả thiết bị BY_QUANTITY.
 * Mỗi row = 1 tình trạng (GOOD / DAMAGED / LOST) với số lượng tương ứng.
 * Unique per (borrow_request_line_id, condition).
 */
@Entity
@Table(name = "borrow_return_quantity_breakdown")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowReturnQuantityBreakdown extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_request_line_id", nullable = false)
    private BorrowRequestDetail borrowRequestDetail;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition", nullable = false, length = 15)
    private ItemCondition condition;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    /**
     * TRUE = current early-return batch awaiting admin confirm;
     * FALSE = confirmed history from a previous batch.
     */
    @Builder.Default
    @Column(name = "is_pending", nullable = false)
    private boolean pending = false;
}
