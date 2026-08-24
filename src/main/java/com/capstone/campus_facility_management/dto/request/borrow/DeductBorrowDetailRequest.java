package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Admin trừ số lượng trên dòng trước khi duyệt.
 * {@code quantity} = số lượng muốn trừ (7 − 4 → nhập 4).
 * BY_SERIAL: {@code skuIds} phải có đúng {@code quantity} phần tử.
 */
@Getter
@Setter
@NoArgsConstructor
public class DeductBorrowDetailRequest {

    /** Số lượng muốn trừ khỏi đơn. */
    @NotNull(message = "Vui lòng nhập số lượng muốn trừ.")
    @Min(value = 1, message = "Số lượng trừ phải ít nhất 1.")
    private Integer quantity;

    /** Serial loại khỏi FIFO lúc duyệt — bắt buộc với BY_SERIAL, size = quantity. */
    private List<UUID> skuIds;
}
