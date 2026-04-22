package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.CreateCategoryRequest;
import com.capstone.campus_facility_management.dto.request.UpdateCategoryRequest;
import com.capstone.campus_facility_management.dto.response.CategoryResponse;
import com.capstone.campus_facility_management.service.EquipmentCategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipments/categories")
@RequiredArgsConstructor
public class EquipmentCategoryController {

    private final EquipmentCategoryService categoryService;

    // ── API #1: GET /api/v1/equipments/categories ─────────────
    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getAllCategories() {
        return ResponseEntity.ok(
                ApiResponse.ok(categoryService.getAllCategories(), "Categories retrieved successfully.")
        );
    }

    // ── API #2: GET /api/v1/equipments/categories/{id} ────────
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CategoryResponse>> getCategoryById(@PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(categoryService.getCategoryById(id), "Category retrieved successfully.")
        );
    }

    // ── API #3: POST /api/v1/equipments/categories ────────────
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CategoryResponse>> createCategory(
            @Valid @RequestBody CreateCategoryRequest request) {
        CategoryResponse response = categoryService.createCategory(request);
        return ResponseEntity.status(201)
                .body(ApiResponse.ok(response, "Category created successfully."));
    }

    // ── API #4: PUT /api/v1/equipments/categories/{id} ────────
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CategoryResponse>> updateCategory(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCategoryRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(categoryService.updateCategory(id, request), "Category updated successfully.")
        );
    }

    // ── API #5: DELETE /api/v1/equipments/categories/{id} ─────
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteCategory(@PathVariable UUID id) {
        categoryService.deleteCategory(id);
        return ResponseEntity.ok(ApiResponse.ok(null, "Category deleted successfully."));
    }
}
