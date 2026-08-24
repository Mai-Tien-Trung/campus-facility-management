package com.capstone.campus_facility_management.dto.response.borrow;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Thông tin một serial khả dụng để admin chọn khi trừ kho thủ công (BY_SERIAL).
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AvailableSkuResponse {
    private UUID skuId;
    private String skuCode;
}
