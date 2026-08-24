package com.capstone.campus_facility_management.dto.request.repair;

import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairVendorType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
public class UpdateRepairTicketRequest {

    @NotBlank(message = "Tên phiếu sửa chữa không được để trống")
    private String title;

    /** Ghi chú — có thể để trống để xóa ghi chú */
    private String notes;

    private RepairTicketPriority priority;

    @Size(max = 300, message = "Khu vực tối đa 300 ký tự")
    private String location;

    private OffsetDateTime expectedStartAt;

    private RepairVendorType vendorType;

    @Size(max = 200, message = "Tên đơn vị sửa tối đa 200 ký tự")
    private String vendorName;
}
