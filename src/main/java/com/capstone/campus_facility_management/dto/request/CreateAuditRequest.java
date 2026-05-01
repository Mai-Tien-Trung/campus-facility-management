package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class CreateAuditRequest {

    @NotNull(message = "equipmentId không được để trống")
    private UUID equipmentId;

    /**
     * Số lượng thực tế Admin đếm được (total_quantity mới).
     * Giá trị 0 hợp lệ — nghĩa là không còn thiết bị nào.
     */
    @NotNull(message = "newQty không được để trống")
    @Min(value = 0, message = "newQty phải >= 0")
    private Integer newQty;

    @NotBlank(message = "Lý do điều chỉnh không được để trống")
    private String reason;

    /**
     * Bắt buộc khi: managementType = BY_SERIAL VÀ newQty < total_quantity hiện tại.
     * Mỗi UUID phải là SKU đang ở trạng thái AVAILABLE thuộc equipment này.
     * Validation chi tiết được thực hiện tại Service layer.
     */
    private List<UUID> lostSkuIds;
}
