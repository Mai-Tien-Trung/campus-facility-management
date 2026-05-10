package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateItemQuantityRequest {

    /**
     * Số lượng Admin đếm thực tế.
     *
     * <p><b>Nullable — được phép gửi null:</b><br>
     * {@code null} = Admin xóa số đã nhập / chọn bỏ qua thiết bị này.<br>
     * Khi complete phiếu: item có {@code countedQuantity = null} sẽ bị bỏ qua
     * (không tạo audit record, giữ nguyên số lượng hệ thống).</p>
     *
     * <p>{@code @Min(0)} chỉ áp dụng khi có giá trị — chặn số âm.</p>
     */
    @Min(value = 0, message = "Số lượng đếm được phải >= 0")
    private Integer countedQuantity;
}
