package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class CreateEquipmentRequest {

    @NotBlank(message = "Equipment name is required.")
    @Size(max = 150, message = "Equipment name must not exceed 150 characters.")
    private String name;

    private String description;

    /** UUID của category — nullable, không bắt buộc chọn khi tạo */
    private UUID categoryId;

    /** UUID của brand — nullable, không bắt buộc chọn khi tạo */
    private UUID brandId;

    /**
     * URL ảnh từ Cloudinary — điền sau khi upload qua API #16.
     * Nullable: trả về null nếu chưa có ảnh (không trả chuỗi rỗng).
     */
    private String imageUrl;

    /**
     * Bắt buộc chọn loại quản lý khi tạo mới.
     * Không được thay đổi sau khi đã nhập kho (đã có SKU).
     */
    @NotNull(message = "Management type is required.")
    private ManagementType managementType;
}
