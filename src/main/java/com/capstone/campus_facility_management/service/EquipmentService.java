package com.capstone.campus_facility_management.service;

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
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.RepairItemResult;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.time.OffsetDateTime;
import java.util.List;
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
     * Lấy danh sách thiết bị kèm {@code remainingInWindow} — số lượng còn khả dụng
     * trong khung thời gian mượn được chọn.
     * Tính bằng: {@code usableCapacity - sumOverlappingDemand(DRAFT|PENDING|APPROVED|BORROWED|OVERDUE|RETURNING)}.
     * usableCapacity loại trừ DAMAGED/LOST (và MAINTENANCE với BY_SERIAL).
     *
     * @param borrowDate ngày/giờ bắt đầu mượn
     * @param returnDate ngày/giờ kết thúc mượn (exclusive)
     */
    Page<EquipmentResponse> getEquipmentsAvailability(
            UUID categoryId,
            UUID brandId,
            String keyword,
            ManagementType managementType,
            OffsetDateTime borrowDate,
            OffsetDateTime returnDate,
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

    /**
     * Upload ảnh cho thiết bị và cập nhật imageUrl.
     * Ảnh cũ sẽ bị xoá khỏi Cloudinary nếu tồn tại.
     *
     * @param id   UUID của thiết bị
     * @param file file ảnh cần upload (image/*, tối đa 20 MB)
     * @return EquipmentResponse với imageUrl mới
     */
    EquipmentResponse uploadEquipmentImage(UUID id, MultipartFile file);

    /** Xóa ảnh riêng để thiết bị quay lại dùng ảnh mặc định của category. */
    EquipmentResponse deleteEquipmentImage(UUID id);

    /**
     * API #17 — Thống kê tổng quan kho.
     * totalAvailable/totalInStock = SUM(quantity) — áp dụng cả BY_SERIAL và BY_QUANTITY.
     * totalReserved/Borrowed/... = COUNT(SKU) — chỉ BY_SERIAL.
     */
    InventoryStatsResponse getStats();

    /**
     * API #18 — Nhập thêm kho.
     * BY_SERIAL: tự sinh mã SKU, sequence tính từ MAX hiện có (an toàn khi có delete).
     * BY_QUANTITY: chỉ tăng số lượng, không tạo SKU.
     * Dùng Pessimistic Lock để tránh race condition.
     */
    ImportStockResponse importStock(UUID id, ImportStockRequest request);

    /**
     * API #19 — Danh sách SKU của 1 thiết bị.
     * status = null → trả tất cả.
     * BY_QUANTITY → trả [] (không throw lỗi).
     */
    List<EquipmentSkuResponse> getSkusByEquipment(
            UUID id,
            SkuStatus status,
            UUID batchId,
            OffsetDateTime warrantyFrom,
            OffsetDateTime warrantyTo
    );

    /**
     * Lấy danh sách lô nhập kho của 1 thiết bị, hỗ trợ filter.
     * - batchId = null → trả tất cả lô
     * - batchId != null → trả đúng 1 lô đó (list 1 phần tử hoặc rỗng)
     * - warrantyFrom/To = null → bỏ qua filter ngày bảo hành
     */
    List<com.capstone.campus_facility_management.dto.response.ImportBatchResponse> getImportBatches(
            UUID equipmentId,
            UUID batchId,
            OffsetDateTime warrantyFrom,
            OffsetDateTime warrantyTo
    );

    /**
     * API #20 — Cập nhật trạng thái 1 mã SKU.
     * Chỉ cho phép các transition trong matrix "Warehouse phụ trách".
     * Từ chối 400 nếu SKU đang BORROWED hoặc RESERVED.
     * Dùng Pessimistic Lock để tránh race condition.
     */
    EquipmentSkuResponse updateSkuStatus(UUID itemId, UpdateSkuStatusRequest request);

    /**
     * Chuyển trạng thái SKU theo matrix kho — dùng nội bộ (repair flow, scheduler, …).
     * Admin API {@link #updateSkuStatus} gọi method này với {@code ADMIN_STATUS_UPDATE}.
     */
    void applyWarehouseSkuStatus(
            UUID skuId,
            SkuStatus to,
            SkuLogSource source,
            UUID changedBy,
            String notes);

    /**
     * Ghi kết quả sửa chữa cho thiết bị BY_QUANTITY — REPAIRED tăng available,
     * UNREPAIRABLE tăng forSaleQuantity (total không đổi).
     */
    void applyQuantityRepairResult(
            UUID equipmentId,
            int quantity,
            RepairItemResult result,
            UUID changedBy,
            String notes);

    /** FOR_SALE → DISPOSED + giảm totalQuantity 1 (BY_SERIAL). */
    void liquidateForSaleSku(UUID skuId, UUID adminId, String notes);

    /** Giảm forSaleQuantity và totalQuantity (BY_QUANTITY). */
    void liquidateForSaleQuantity(UUID equipmentId, int quantity, UUID adminId, String notes);

    /**
     * API #21 — Xuất danh sách SKU để in nhãn.
     * Query theo list skuIds, trả về danh sách SKU tương ứng.
     */
    List<EquipmentSkuResponse> printLabels(PrintLabelsRequest request);

    /**
     * QR Scanner — Tra cứu SKU theo skuCode.
     * Dùng cho web-based QR scanner: FE quét mã → gọi API này để lấy thông tin SKU.
     * Throw ResourceNotFoundException (404) nếu không tìm thấy hoặc equipment đã bị xóa.
     */
    EquipmentSkuResponse lookupBySkuCode(String skuCode);

    /**
     * E1 — Export toàn bộ danh sách thiết bị ra CSV (server-side).
     * Áp dụng cùng bộ filter như GET /equipments nhưng không phân trang.
     * File CSV có BOM UTF-8 để Excel mở đúng tiếng Việt.
     */
    byte[] exportEquipmentsCsv(UUID categoryId, UUID brandId, String keyword, ManagementType managementType);

    /**
     * E2 — Export danh sách SKU của 1 thiết bị ra CSV (server-side).
     * status = null → export tất cả trạng thái.
     * Throw ResourceNotFoundException nếu equipment không tồn tại.
     */
    byte[] exportEquipmentSkusCsv(UUID equipmentId, SkuStatus status);

    /**
     * B2 — Export danh sách mã tem kiểm kê của 1 lô BY_QUANTITY ra Excel.
     * Mỗi tem được sinh từ batchCode + số thứ tự trong lô, không tạo bản ghi tem riêng.
     */
    byte[] exportBatchLabels(UUID equipmentId, UUID batchId);

    /**
     * W1 — Cập nhật thông tin bảo hành của 1 SKU (application/json).
     * - warrantyStartedAt != null  → cập nhật ngày bắt đầu bảo hành
     * - warrantyExpiresAt != null  → cập nhật ngày hết hạn
     * - contractNumber != null     → cập nhật số hợp đồng trên lô ("" = xóa)
     * Throw ResourceNotFoundException (404) nếu SKU không tồn tại hoặc equipment đã bị xóa.
     */
    EquipmentSkuResponse updateSkuWarranty(UUID itemId, UpdateSkuWarrantyRequest request);

    /**
     * T1 — Tải file Excel mẫu import kho.
     * Trả về file .xlsx với header đúng chuẩn và 2 dòng ví dụ để Admin biết cách điền.
     */
    byte[] downloadImportTemplate();

    /** Preview hoặc thực hiện import kho hàng loạt từ file Excel .xlsx. */
    BulkImportResponse importBulk(MultipartFile file, boolean preview);
}
