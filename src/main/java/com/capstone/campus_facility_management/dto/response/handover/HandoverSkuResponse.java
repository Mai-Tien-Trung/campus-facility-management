package com.capstone.campus_facility_management.dto.response.handover;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class HandoverSkuResponse {
    private UUID skuId;
    private String skuCode;
    /** Tình trạng khai báo bởi A khi tạo bàn giao (null cho dữ liệu cũ). */
    private ItemCondition condition;
    /** Tình trạng xác nhận bởi B khi chấp nhận (final authority; null nếu chưa accepted). */
    private ItemCondition acceptedCondition;
}
