package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.CreateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.UpdateEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.EquipmentResponse;
import com.capstone.campus_facility_management.service.EquipmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipments")
@RequiredArgsConstructor
public class EquipmentController {

    private final EquipmentService equipmentService;

    // ── API #11: GET /api/v1/equipments ───────────────────────
    /**
     * Lấy danh sách thiết bị — hỗ trợ filter, tìm kiếm, phân trang, sắp xếp.
     *
     * Query params (tất cả optional):
     *   - categoryId : UUID   — lọc theo category
     *   - brandId    : UUID   — lọc theo brand
     *   - keyword    : String — tìm kiếm theo tên (không phân biệt hoa thường)
     *   - managementType : BY_SERIAL | BY_QUANTITY
     *   - page       : int    — trang bắt đầu từ 0 (default: 0)
     *   - size       : int    — số item mỗi trang (default: 10)
     *   - sort       : String — VD: "name,asc" hoặc "createdAt,desc"
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Page<EquipmentResponse>>> getAllEquipments(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ManagementType managementType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {

        String[] sortParts = sort.split(",");
        String sortField = sortParts[0];
        Sort.Direction direction = sortParts.length > 1
                && sortParts[1].equalsIgnoreCase("asc")
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;

        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sortField));

        Page<EquipmentResponse> result = equipmentService.getAllEquipments(
                categoryId, brandId, keyword, managementType, pageable);

        return ResponseEntity.ok(ApiResponse.ok(result, "Equipments retrieved successfully."));
    }

    // ── API #12: GET /api/v1/equipments/{id} ──────────────────
    /**
     * Xem chi tiết 1 thiết bị theo ID.
     * Không trả về danh sách SKU — dùng API #19 để xem SKU.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<EquipmentResponse>> getEquipmentById(@PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(equipmentService.getEquipmentById(id), "Equipment retrieved successfully."));
    }

    // ── API #13: POST /api/v1/equipments ──────────────────────
    /**
     * Tạo thiết bị mới trong catalog.
     * Yêu cầu role ADMIN.
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> createEquipment(
            @Valid @RequestBody CreateEquipmentRequest request) {
        EquipmentResponse response = equipmentService.createEquipment(request);
        return ResponseEntity.status(201)
                .body(ApiResponse.ok(response, "Equipment created successfully."));
    }

    // ── API #14: PUT /api/v1/equipments/{id} ──────────────────
    /**
     * Cập nhật thông tin thiết bị.
     * Guard: không cho đổi managementType nếu đã có SKU trong kho (409 Conflict).
     * Yêu cầu role ADMIN.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> updateEquipment(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateEquipmentRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(equipmentService.updateEquipment(id, request), "Equipment updated successfully."));
    }

    // ── API #15: DELETE /api/v1/equipments/{id} ───────────────
    /**
     * Soft delete thiết bị (deleted_at = now()).
     * Guard: từ chối nếu còn SKU đang borrowed hoặc reserved (409 Conflict).
     * Yêu cầu role ADMIN.
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteEquipment(@PathVariable UUID id) {
        equipmentService.deleteEquipment(id);
        return ResponseEntity.ok(ApiResponse.ok(null, "Equipment deleted successfully."));
    }

    // ── UPLOAD ẢNH THIẾT BỊ ───────────────────────────────────
    /**
     * Upload / thay thế ảnh của thiết bị.
     * - Content-Type: multipart/form-data
     * - Form field: "file" (image/*, tối đa 5 MB)
     * - Ảnh cũ sẽ bị xoá khỏi Cloudinary tự động.
     * Yêu cầu role ADMIN.
     */
    @PatchMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> uploadEquipmentImage(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file) {
        EquipmentResponse response = equipmentService.uploadEquipmentImage(id, file);
        return ResponseEntity.ok(ApiResponse.ok(response, "Equipment image uploaded successfully."));
    }
}
