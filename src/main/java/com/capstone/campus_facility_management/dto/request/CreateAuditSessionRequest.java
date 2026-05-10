package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.AuditScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateAuditSessionRequest {

    @NotBlank(message = "Tên phiếu kiểm kê không được để trống")
    private String name;

    /** Ghi chú lý do / mô tả thêm — không bắt buộc */
    private String notes;

    @NotNull(message = "Scope không được để trống")
    private AuditScope scope;
}
