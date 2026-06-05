package com.capstone.campus_facility_management.dto.request.returnEquipments;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Payload gửi khi admin xác nhận trả từng dòng thiết bị.
 *
 * - {@code finalCondition} : Ghi đè tình trạng user báo cáo cho thiết bị BY_QUANTITY.
 *                            Bỏ qua nếu thiết bị là BY_SERIAL.
 * - {@code skuConditions}  : Ghi đè tình trạng từng SKU cho thiết bị BY_SERIAL.
 *                            Sử dụng {@link SkuConditionRequest} dùng chung với return flow.
 * - {@code adminNote}      : Ghi chú tùy chọn của admin.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmReturnDetailRequest {

    /**
     * Tình trạng thực tế admin xác nhận khi kiểm tra (BY_QUANTITY).
     * Nếu null, giữ nguyên tình trạng user đã báo cáo.
     */
    private ItemCondition finalCondition;

    /**
     * Ghi đè tình trạng từng SKU (BY_SERIAL).
     * Nếu null hoặc rỗng, giữ nguyên tình trạng user đã báo cáo.
     */
    @Valid
    private List<SkuConditionRequest> skuConditions;

    /** Ghi chú của admin (tuỳ chọn). */
    private String adminNote;
}
