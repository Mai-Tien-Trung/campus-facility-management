package com.capstone.campus_facility_management.dto.request.handover;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.UUID;

/**
 * Request tạo yêu cầu bàn giao tài sản (từ borrower A — đơn OVERDUE).
 *
 * <p>Chỉ đúng một trong hai field được điền:
 * <ul>
 *   <li>BY_QUANTITY: {@code transferQuantity} > 0</li>
 *   <li>BY_SERIAL: {@code skuIds} không rỗng</li>
 * </ul>
 */
@Data
public class CreateHandoverRequest {

    /** UUID của dòng thiết bị trong đơn mượn OVERDUE (from_detail_id) */
    private UUID fromDetailId;

    /**
     * BY_QUANTITY — số lượng cần bàn giao.
     * Phải > 0 và ≤ số lượng transferable của A và ≤ số lượng B cần.
     */
    @Min(value = 1, message = "Số lượng bàn giao phải ≥ 1")
    private Integer transferQuantity;

    /**
     * BY_SERIAL — danh sách SKU ID (equipment_skus.id) được chọn.
     * Phải thuộc assignedSkus của đơn A và còn transferable.
     */
    @Size(min = 1, message = "Phải chọn ít nhất 1 SKU để bàn giao")
    private List<UUID> skuIds;

    /** Ghi chú từ borrower A */
    private String borrowerNote;
}
