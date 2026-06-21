package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateCategoryRequest {

    @Size(max = 100, message = "Category name must not exceed 100 characters.")
    private String name;          // null = giữ nguyên tên cũ

    private String description;   // null = giữ nguyên mô tả cũ

    private String imageUrl;      // null = giữ nguyên ảnh cũ
}
