package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateCategoryRequest;
import com.capstone.campus_facility_management.dto.request.UpdateCategoryRequest;
import com.capstone.campus_facility_management.dto.response.CategoryResponse;

import java.util.List;
import java.util.UUID;

public interface EquipmentCategoryService {

    List<CategoryResponse> getAllCategories();

    CategoryResponse getCategoryById(UUID id);

    CategoryResponse createCategory(CreateCategoryRequest request);

    CategoryResponse updateCategory(UUID id, UpdateCategoryRequest request);

    void deleteCategory(UUID id);
}
