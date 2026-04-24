package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.UpdateEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.EquipmentResponse;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface EquipmentService {

    /**
     * API #11 — Lấy danh sách thiết bị với bộ lọc động.
     * Tất cả params đều optional; null = bỏ qua filter đó.
     */
    Page<EquipmentResponse> getAllEquipments(
            UUID categoryId,
            UUID brandId,
            String keyword,
            ManagementType managementType,
            Pageable pageable
    );

    /**
     * API #12 — Xem chi tiết 1 thiết bị theo ID.
     */
    EquipmentResponse getEquipmentById(UUID id);

    /**
     * API #13 — Thêm thiết bị mới vào catalog.
     */
    EquipmentResponse createEquipment(CreateEquipmentRequest request);

    /**
     * API #14 — Cập nhật thông tin thiết bị.
     * Guard: không cho đổi managementType nếu đã có SKU trong kho.
     */
    EquipmentResponse updateEquipment(UUID id, UpdateEquipmentRequest request);

    /**
     * API #15 — Soft delete thiết bị.
     * Guard: từ chối nếu còn SKU đang borrowed hoặc reserved.
     */
    void deleteEquipment(UUID id);
}
