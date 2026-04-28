package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class UpdateEquipmentRequest {

    @Size(max = 150, message = "Equipment name must not exceed 150 characters.")
    private String name;

    private String description;

    /** null = giữ nguyên category cũ. Project không hỗ trợ gỡ liên kết qua null. */
    private UUID categoryId;

    /** null = giữ nguyên brand cũ. Project không hỗ trợ gỡ liên kết qua null. */
    private UUID brandId;

    private String imageUrl;

    /**
     * Cho phép đổi managementType — nhưng guard ở Service:
     * Nếu đã có SKU trong kho → throw ConflictException.
     * Nếu chưa có SKU → được phép đổi.
     */
    private ManagementType managementType;
}
