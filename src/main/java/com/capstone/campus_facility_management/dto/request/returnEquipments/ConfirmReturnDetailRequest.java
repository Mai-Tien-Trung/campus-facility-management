package com.capstone.campus_facility_management.dto.request.returnEquipments;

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
 * - {@code quantityBreakdown} : Ghi đè phân bổ số lượng theo tình trạng (BY_QUANTITY).
 *                               Bỏ qua nếu thiết bị là BY_SERIAL.
 * - {@code skuConditions}     : Ghi đè tình trạng từng SKU cho thiết bị BY_SERIAL.
 *                               Sử dụng {@link SkuConditionRequest} dùng chung với return flow.
 * - {@code adminNote}         : Ghi chú tùy chọn của admin.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmReturnDetailRequest {

    /**
     * Ghi đè phân bổ số lượng theo tình trạng (BY_QUANTITY).
     * Nếu null hoặc rỗng, giữ nguyên breakdown user đã báo cáo.
     * Early return: tổng phải bằng số lượng đang pending (không phải full requestedQuantity).
     */
    @Valid
    private List<QuantityBreakdownRequest> quantityBreakdown;

    /**
     * Ghi đè tình trạng từng SKU (BY_SERIAL).
     * Nếu null hoặc rỗng, giữ nguyên tình trạng user đã báo cáo.
     * Early return: chỉ áp dụng cho SKU đang pending return.
     */
    @Valid
    private List<SkuConditionRequest> skuConditions;

    /** Ghi chú của admin (tuỳ chọn). */
    private String adminNote;
}
