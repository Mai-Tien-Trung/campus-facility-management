package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.response.ImportBatchResponse;
import com.capstone.campus_facility_management.dto.request.CreateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.ImportStockRequest;
import com.capstone.campus_facility_management.dto.request.PrintLabelsRequest;
import com.capstone.campus_facility_management.dto.request.UpdateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.UpdateSkuStatusRequest;
import com.capstone.campus_facility_management.dto.request.UpdateSkuWarrantyRequest;
import com.capstone.campus_facility_management.dto.response.EquipmentResponse;
import com.capstone.campus_facility_management.dto.response.EquipmentSkuResponse;
import com.capstone.campus_facility_management.dto.response.ImportStockResponse;
import com.capstone.campus_facility_management.dto.response.InventoryStatsResponse;
import com.capstone.campus_facility_management.dto.response.BulkImportResponse;
import com.capstone.campus_facility_management.service.EquipmentService;
import com.capstone.campus_facility_management.utils.WarrantyMonthRange;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipments")
@RequiredArgsConstructor
public class EquipmentController {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter FILENAME_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd_MM_yyyy");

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

    // ── GET /api/v1/equipments/availability — danh sách kèm remainingInWindow ──
    /**
     * Lấy danh sách thiết bị kèm số lượng còn khả dụng trong khung thời gian mượn.
     * {@code remainingInWindow = usableCapacity - sum(demand của DRAFT/PENDING/APPROVED/BORROWED/OVERDUE/RETURNING trong khung giờ)}.
     * usableCapacity loại trừ DAMAGED/LOST (và MAINTENANCE với BY_SERIAL).
     *
     * Query params bắt buộc: borrowDate, returnDate (ISO-8601 offset).
     * Params optional: categoryId, brandId, keyword, managementType, page, size, sort.
     */
    @GetMapping("/availability")
    public ResponseEntity<ApiResponse<Page<EquipmentResponse>>> getEquipmentsAvailability(
            @RequestParam OffsetDateTime borrowDate,
            @RequestParam OffsetDateTime returnDate,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ManagementType managementType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "name,asc") String sort) {

        if (!borrowDate.isBefore(returnDate)) {
            throw new com.capstone.campus_facility_management.exception.BadRequestException(
                    "borrowDate phải trước returnDate.");
        }

        String[] sortParts = sort.split(",");
        Sort.Direction direction = sortParts.length > 1 && sortParts[1].equalsIgnoreCase("asc")
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sortParts[0]));

        Page<EquipmentResponse> result = equipmentService.getEquipmentsAvailability(
                categoryId, brandId, keyword, managementType, borrowDate, returnDate, pageable);

        return ResponseEntity.ok(ApiResponse.ok(result, "Equipment availability retrieved."));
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
     * - Form field: "file" (image/*, tối đa 20 MB)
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

    @DeleteMapping("/{id}/image")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> deleteEquipmentImage(@PathVariable UUID id) {
        EquipmentResponse response = equipmentService.deleteEquipmentImage(id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Equipment image removed successfully."));
    }

    // ── API #17: GET /api/v1/equipments/stats ─────────────────
    /**
     * Thống kê tổng quan kho:
     * - totalTypes, totalInStock, totalAvailable = SUM(quantity) — cả BY_SERIAL và BY_QUANTITY
     * - totalReserved/Borrowed/... = COUNT(SKU) — chỉ BY_SERIAL
     */
    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<InventoryStatsResponse>> getStats() {
        return ResponseEntity.ok(ApiResponse.ok(equipmentService.getStats(), "Stats retrieved successfully."));
    }

    // ── API #18: POST /api/v1/equipments/{id}/import ──────────
    /**
     * Nhập thêm kho:
     * - BY_SERIAL: tự sinh mã SKU (sequence tính từ MAX hiện có)
     * - BY_QUANTITY: chỉ tăng số lượng, trả createdSkus = []
     * Dùng Pessimistic Lock bên service để tránh race condition.
     */
    @PostMapping("/{id}/import")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ImportStockResponse>> importStock(
            @PathVariable UUID id,
            @Valid @RequestBody ImportStockRequest request) {
        ImportStockResponse response = equipmentService.importStock(id, request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Stock imported successfully."));
    }

    // ── API #19: GET /api/v1/equipments/{id}/items ────────────
    /**
     * Danh sách SKU của 1 thiết bị.
     * - status (optional): lọc theo trạng thái SKU; null = trả tất cả
     * - batchId (optional): lọc SKU thuộc một lô nhập
     * - warrantyFrom/warrantyTo (optional): khoảng tháng hết hạn bảo hành, MM/yyyy
     * - BY_QUANTITY: trả [] (không throw lỗi)
     */
    @GetMapping("/{id}/items")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<ApiResponse<List<EquipmentSkuResponse>>> getSkusByEquipment(
            @PathVariable UUID id,
            @RequestParam(required = false) SkuStatus status,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyFrom,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyTo) {
        WarrantyMonthRange range = WarrantyMonthRange.of(warrantyFrom, warrantyTo);
        List<EquipmentSkuResponse> skus = equipmentService.getSkusByEquipment(
                id, status, batchId, range.from(), range.to());
        return ResponseEntity.ok(ApiResponse.ok(skus, "SKUs retrieved successfully."));
    }

    // ── API B1: GET /api/v1/equipments/{id}/batches ────────────
    /**
     * Lấy danh sách lô nhập kho của 1 thiết bị, hỗ trợ filter.
     * Query params (tất cả optional):
     *   - batchId      : UUID   — lấy đúng 1 lô cụ thể
     *   - warrantyFrom : MM/yyyy — bảo hành hết hạn từ tháng này
     *   - warrantyTo   : MM/yyyy — bảo hành hết hạn đến hết tháng này
     * Dùng chung cho cả BY_SERIAL và BY_QUANTITY.
     */
    @GetMapping("/{id}/batches")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ImportBatchResponse>>> getImportBatches(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyFrom,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyTo) {
        WarrantyMonthRange range = WarrantyMonthRange.of(warrantyFrom, warrantyTo);
        List<ImportBatchResponse> batches = equipmentService.getImportBatches(
                id, batchId, range.from(), range.to());
        return ResponseEntity.ok(ApiResponse.ok(batches, "Import batches retrieved successfully."));
    }

    // ── API B2: GET /api/v1/equipments/{id}/batches/{batchId}/labels/export ────────────
    /**
     * Tải danh sách mã tem kiểm kê cho 1 lô BY_QUANTITY.
     * Mã tem được sinh theo format: {batchCode}-{sequence}, ví dụ IMP-GHN-20260722-001-0001.
     * Không tạo SKU và không tạo bản ghi tem riêng trong database.
     */
    @GetMapping("/{id}/batches/{batchId}/labels/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportBatchLabels(
            @PathVariable UUID id,
            @PathVariable UUID batchId) {

        byte[] xlsx = equipmentService.exportBatchLabels(id, batchId);
        String filename = "tem_kiem_ke_lo_" + batchId + ".xlsx";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(xlsx);
    }

    // ── API #20: PUT /api/v1/equipments/items/{itemId}/status ──────────
    /**
     * Cập nhật trạng thái mã SKU theo matrix hợp lệ.
     * Từ chối 400 nếu SKU đang BORROWED hoặc RESERVED (thuộc thẩm quyền team mượn đồ).
     * Yêu cầu role ADMIN.
     */
    @PutMapping("/items/{itemId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentSkuResponse>> updateSkuStatus(
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateSkuStatusRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(equipmentService.updateSkuStatus(itemId, request), "SKU status updated successfully."));
    }

    // ── QR Scanner: GET /api/v1/equipments/items/lookup?code= ────
    /**
     * Tra cứu SKU theo skuCode — dùng cho web-based QR scanner.
     * FE quét mã QR trên nhãn thiết bị → gọi API này để hiển thị thông tin SKU.
     * Trả 404 nếu skuCode không tồn tại hoặc equipment đã bị soft delete.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/items/lookup")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentSkuResponse>> lookupBySkuCode(
            @RequestParam String code) {
        return ResponseEntity.ok(
                ApiResponse.ok(equipmentService.lookupBySkuCode(code), "SKU found successfully."));
    }

    // ── API #21: POST /api/v1/equipments/items/print-labels ──────

    /**
     * Xuất danh sách SKU để in nhãn.
     * Trả về 404 nếu bất kỳ skuId nào không tồn tại.
     * Yêu cầu role ADMIN.
     */
    @PostMapping("/items/print-labels")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<EquipmentSkuResponse>>> printLabels(
            @Valid @RequestBody PrintLabelsRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(equipmentService.printLabels(request), "Labels data retrieved successfully."));
    }

    // ── E1: GET /api/v1/equipments/export ─────────────────────
    /**
     * Export toàn bộ danh sách thiết bị ra CSV (server-side).
     * Áp dụng cùng bộ filter như GET /equipments, nhưng không phân trang.
     * Trả file CSV với BOM UTF-8 để Excel mở đúng tiếng Việt.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportEquipmentsCsv(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ManagementType managementType) {

        byte[] csv = equipmentService.exportEquipmentsCsv(categoryId, brandId, keyword, managementType);
        String filename = "thiet_bi_" + todayForFilename() + ".csv";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    // ── E2: GET /api/v1/equipments/{id}/items/export ──────────
    /**
     * Export danh sách SKU của 1 thiết bị ra CSV (server-side).
     * status (optional): lọc theo trạng thái SKU; null = xuất tất cả.
     * Trả 404 nếu equipment không tồn tại.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/{id}/items/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportEquipmentSkusCsv(
            @PathVariable UUID id,
            @RequestParam(required = false) SkuStatus status) {

        byte[] csv = equipmentService.exportEquipmentSkusCsv(id, status);
        // Sanitize tên thiết bị để dùng trong filename (giữ lại chữ/số/gạch ngang/gạch dưới)
        String equipmentName = sanitizeFilenamePart(equipmentService.getEquipmentById(id).getName(), "equipment");
        String filename = "sku_" + equipmentName + "_"
                + todayForFilename() + ".csv";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    // ── W1: PATCH /api/v1/equipments/items/{itemId}/warranty ──────
    /**
     * Cập nhật thông tin bảo hành của 1 SKU.
     * Content-Type: application/json
     * Body fields (tất cả optional — null = giữ nguyên):
     *   - warrantyStartedAt : ISO-8601 — ngày bắt đầu bảo hành
     *   - warrantyExpiresAt : ISO-8601 — ngày hết hạn
     *   - contractNumber    : String  — số hợp đồng ("" = xóa)
     * Yêu cầu role ADMIN.
     */
    @PatchMapping("/items/{itemId}/warranty")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EquipmentSkuResponse>> updateSkuWarranty(
            @PathVariable UUID itemId,
            @RequestBody UpdateSkuWarrantyRequest request) {

        EquipmentSkuResponse response = equipmentService.updateSkuWarranty(itemId, request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Warranty info updated successfully."));
    }

    // ── T1: GET /api/v1/equipments/import-template ──────────
    /**
     * Tải file Excel mẫu nhập kho.
     * Trả về file .xlsx với header đúng chuẩn, dòng hướng dẫn và 2 dòng dữ liệu mẫu.
     * Admin tải về, điền dữ liệu vào rồi gọi API import bulk.
     * Yêu cầu role ADMIN.
     */
    @GetMapping("/import-template")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadImportTemplate() {
        byte[] xlsx = equipmentService.downloadImportTemplate();
        String filename = "mau_nhap_kho_thiet_bi.xlsx";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(xlsx);
    }

    @PostMapping(value = "/import-bulk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<BulkImportResponse>> importBulk(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "preview", defaultValue = "false") boolean preview) {
        BulkImportResponse response = equipmentService.importBulk(file, preview);
        String message = preview ? "Bulk import preview generated." : "Bulk import completed.";
        return ResponseEntity.ok(ApiResponse.ok(response, message));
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
