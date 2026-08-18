package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Snapshot một dòng phân bổ tình trạng người mượn báo cáo (BY_QUANTITY).
 * Lưu JSON trên {@code borrow_request_lines.lecturer_quantity_breakdown}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConditionQuantitySnapshot {

    private ItemCondition condition;
    private int quantity;
}
