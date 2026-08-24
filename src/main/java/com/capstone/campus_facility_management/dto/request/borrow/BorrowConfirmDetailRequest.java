package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BorrowConfirmDetailRequest {

    /**
     * Nơi giáo viên đến lấy thiết bị — chỉ text hiển thị, không ảnh hưởng inventory.
     */
    @NotBlank(message = "Vui lòng nhập nơi lấy thiết bị.")
    @Size(max = 200, message = "Nơi lấy thiết bị tối đa 200 ký tự.")
    private String pickupLocation;
}
