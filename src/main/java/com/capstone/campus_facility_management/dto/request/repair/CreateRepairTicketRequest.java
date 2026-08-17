package com.capstone.campus_facility_management.dto.request.repair;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateRepairTicketRequest {

    @NotBlank(message = "Tên phiếu sửa chữa không được để trống")
    private String title;

    /** Ghi chú mô tả — không bắt buộc */
    private String notes;
}
