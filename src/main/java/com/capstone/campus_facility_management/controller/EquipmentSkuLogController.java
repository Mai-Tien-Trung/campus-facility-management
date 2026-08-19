package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.SkuLogResponse;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipments")
@RequiredArgsConstructor
public class EquipmentSkuLogController {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter FILENAME_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd_MM_yyyy");

    private final EquipmentSkuLogService skuLogService;
    private final EquipmentRepository    equipmentRepository;
    private final EquipmentSkuRepository   skuRepository;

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

    // ── E3: GET /api/v1/equipments/{id}/items/logs/export ─────────────────────
    /**
     * Export toàn bộ lịch sử trạng thái SKU của 1 thiết bị ra CSV.
     * Trả 404 nếu equipment không tồn tại.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/{id}/items/logs/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportEquipmentSkuLogsCsv(
            @PathVariable UUID id) {

        byte[] csv = skuLogService.exportEquipmentSkuLogsCsv(id);
        String equipmentName = equipmentRepository.findById(id)
                .map(e -> sanitizeFilenamePart(e.getName(), "equipment"))
                .orElse("equipment");
        String filename = "logs_" + equipmentName + "_"
                + todayForFilename() + ".csv";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    // ── E4: GET /api/v1/equipments/items/{itemId}/logs/export ─────────────────
    /**
     * Export lịch sử trạng thái của 1 SKU cụ thể ra CSV.
     * Trả 404 nếu SKU không tồn tại.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/items/{itemId}/logs/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportSkuLogsCsv(
            @PathVariable UUID itemId) {

        byte[] csv = skuLogService.exportSkuLogsCsv(itemId);
        String skuCode = skuRepository.findById(itemId)
                .map(s -> sanitizeFilenamePart(s.getSkuCode(), "sku"))
                .orElse("sku");
        String filename = "logs_" + skuCode + "_"
                + todayForFilename() + ".csv";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    private static String todayForFilename() {
        return LocalDate.now(VIETNAM_ZONE).format(FILENAME_DATE_FORMATTER);
    }

    private static String sanitizeFilenamePart(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String normalized = Normalizer.normalize(
                        value.replace('Đ', 'D').replace('đ', 'd'),
                        Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-zA-Z0-9_\\-]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");
        return normalized.isBlank() ? fallback : normalized;
    }
}
