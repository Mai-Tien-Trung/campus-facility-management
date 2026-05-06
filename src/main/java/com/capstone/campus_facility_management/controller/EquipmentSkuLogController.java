package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.SkuLogResponse;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipments")
@RequiredArgsConstructor
public class EquipmentSkuLogController {

    private final EquipmentSkuLogService skuLogService;

    // ── API #25: GET /api/v1/equipments/items/{itemId}/logs ───────────────
    /**
     * Lịch sử trạng thái của 1 mã SKU cụ thể.
     * Trả về list sắp xếp mới nhất lên trước.
     * Yêu cầu role ADMIN.
     *
     * Response fields:
     *   - fromStatus    : null khi SKU mới nhập kho lần đầu
     *   - changedByName : null với BORROW_* (hệ thống tự động)
     *   - borrowerName  : null nếu source không liên quan mượn đồ
     */
    @GetMapping("/items/{itemId}/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<SkuLogResponse>>> getLogsBySku(
            @PathVariable UUID itemId) {
        List<SkuLogResponse> logs = skuLogService.getLogsBySku(itemId);
        return ResponseEntity.ok(
                ApiResponse.ok(logs, "SKU status history retrieved successfully."));
    }

    // ── API #26: GET /api/v1/equipments/{id}/items/logs ──────────────────
    /**
     * Toàn bộ lịch sử trạng thái SKU của 1 thiết bị (tất cả mã serial).
     * Hữu ích cho Admin xem "vòng đời" của thiết bị từ khi nhập kho.
     * Trả về list sắp xếp mới nhất lên trước.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/{id}/items/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<SkuLogResponse>>> getLogsByEquipment(
            @PathVariable UUID id) {
        List<SkuLogResponse> logs = skuLogService.getLogsByEquipment(id);
        return ResponseEntity.ok(
                ApiResponse.ok(logs, "Equipment SKU history retrieved successfully."));
    }
}
