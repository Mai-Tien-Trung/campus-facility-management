package com.capstone.campus_facility_management.dto.request.repair;

import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairVendorType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class CreateRepairTicketRequest {

    @NotBlank(message = "Tên phiếu sửa chữa không được để trống")
    private String title;

    /** Ghi chú mô tả — không bắt buộc */
    private String notes;

    private RepairTicketPriority priority;

    @Size(max = 300, message = "Khu vực tối đa 300 ký tự")
    private String location;

    /** Mặc định = now nếu null */
    private OffsetDateTime expectedStartAt;

    private RepairVendorType vendorType;

    @Size(max = 200, message = "Tên đơn vị sửa tối đa 200 ký tự")
    private String vendorName;

    /** SKU DAMAGED (BY_SERIAL) thêm ngay khi tạo — tùy chọn. */
    private List<UUID> skuIds = new ArrayList<>();

    /** Dòng BY_QUANTITY thêm ngay khi tạo — tùy chọn. */
    @Valid
    private List<AddRepairTicketItemsRequest.QuantityItem> quantityItems = new ArrayList<>();
}
