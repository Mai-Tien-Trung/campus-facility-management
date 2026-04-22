package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.CreateBrandRequest;
import com.capstone.campus_facility_management.dto.request.UpdateBrandRequest;
import com.capstone.campus_facility_management.dto.response.BrandResponse;
import com.capstone.campus_facility_management.service.EquipmentBrandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipments/brands")
@RequiredArgsConstructor
public class EquipmentBrandController {

    private final EquipmentBrandService brandService;

    // ── API #6: GET /api/v1/equipments/brands ─────────────────
    @GetMapping
    public ResponseEntity<ApiResponse<List<BrandResponse>>> getAllBrands() {
        return ResponseEntity.ok(
                ApiResponse.ok(brandService.getAllBrands(), "Brands retrieved successfully.")
        );
    }

    // ── API #7: GET /api/v1/equipments/brands/{id} ────────────
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BrandResponse>> getBrandById(@PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(brandService.getBrandById(id), "Brand retrieved successfully.")
        );
    }

    // ── API #8: POST /api/v1/equipments/brands ────────────────
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BrandResponse>> createBrand(
            @Valid @RequestBody CreateBrandRequest request) {
        BrandResponse response = brandService.createBrand(request);
        return ResponseEntity.status(201)
                .body(ApiResponse.ok(response, "Brand created successfully."));
    }

    // ── API #9: PUT /api/v1/equipments/brands/{id} ────────────
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BrandResponse>> updateBrand(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateBrandRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(brandService.updateBrand(id, request), "Brand updated successfully.")
        );
    }

    // ── API #10: DELETE /api/v1/equipments/brands/{id} ────────
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteBrand(@PathVariable UUID id) {
        brandService.deleteBrand(id);
        return ResponseEntity.ok(ApiResponse.ok(null, "Brand deleted successfully."));
    }
}
