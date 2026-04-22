package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateBrandRequest {

    @Size(max = 100, message = "Brand name must not exceed 100 characters.")
    private String name;   // null = giữ nguyên tên cũ
}
