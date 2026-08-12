package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.CompleteAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.CancelAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.ScanSkuRequest;
import com.capstone.campus_facility_management.dto.request.UpdateItemQuantityRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionDetailResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionItemResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionReportResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionScanResultResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionScanSummaryResponse;
import com.capstone.campus_facility_management.common.enums.AuditScanResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface AuditSessionService {

    /**
     * A1 — Tạo phiếu kiểm kê mới (IN_PROGRESS) và pre-populate toàn bộ items.
     * Guard: trả 400 nếu scope không tìm thấy thiết bị nào trong kho.
     */
    AuditSessionResponse createSession(CreateAuditSessionRequest request);

    /**
     * A2 — Danh sách phiếu kiểm kê, mới nhất lên trước, phân trang.
     */
    Page<AuditSessionResponse> getAllSessions(Pageable pageable);

    /**
     * A3 — Chi tiết 1 phiếu kèm toàn bộ items chia 2 nhóm BY_SERIAL / BY_QUANTITY.
     */
    AuditSessionDetailResponse getSessionDetail(UUID sessionId);

    /**
     * A4 — Admin quét barcode SKU → đánh dấu is_found = true.
     * Nếu SKU là isAutoConfirmed → trả 200 với alreadyConfirmed = true (không cần quét).
     * Trả 409 nếu phiếu đã COMPLETED.
     */
    AuditSessionItemResponse scanSku(UUID sessionId, ScanSkuRequest request);

    /**
     * A5 — Admin nhập số lượng đếm thực tế cho 1 BY_QUANTITY item.
     * Với BY_QUANTITY Phase 3, item.systemQuantity là số dự kiến có trong kho,
     * không phải tổng tài sản nếu đang có đơn mượn chưa trả.
     * null = xóa số đã nhập (bỏ qua khi complete).
     * Trả 409 nếu phiếu đã COMPLETED.
     */
    AuditSessionItemResponse updateItemQuantity(UUID sessionId, UUID itemId,
                                                UpdateItemQuantityRequest request);

    /**
     * A6 — Tải file Excel để Admin scan mã kiểm kê vào cột đầu tiên.
     * File kèm SKU cần scan cho BY_SERIAL và mã tem lô tham khảo cho BY_QUANTITY.
     * BY_QUANTITY vẫn chốt chính thức theo tổng số lượng thiết bị trong kho.
     */
    byte[] exportScanTemplate(UUID sessionId);

    /**
     * A7 — Import file Excel chứa mã scan kiểm kê.
     * Kết quả import sẽ replace scan result cũ của phiên.
     */
    AuditSessionScanSummaryResponse importBatchLabelScans(UUID sessionId, MultipartFile file);

    /**
     * Xem tổng hợp kết quả scan/import mã kiểm kê.
     */
    AuditSessionScanSummaryResponse getScanSummary(UUID sessionId);

    /**
     * Xem chi tiết từng dòng result: VALID, DUPLICATE, MISSING, UNKNOWN...
     */
    Page<AuditSessionScanResultResponse> getScanResults(UUID sessionId, AuditScanResult status, Pageable pageable);

    /**
     * Báo cáo tổng hợp theo từng thiết bị cho FE review/in kết quả kiểm kê.
     */
    AuditSessionReportResponse getAuditReport(UUID sessionId);

    /**
     * A8 — Submit phiếu → COMPLETED, cập nhật kho cho các thiết bị có chênh lệch.
     * BY_QUANTITY: delta = countedQuantity - expectedInWarehouse; bỏ qua nếu countedQuantity = null hoặc delta = 0.
     * BY_SERIAL: SKU AVAILABLE chưa tìm thấy và được Admin xác nhận → LOST.
     * Trả 409 nếu phiếu đã COMPLETED.
     */
    AuditSessionResponse completeSession(UUID sessionId, CompleteAuditSessionRequest request);

    /**
     * Hủy phiếu đang IN_PROGRESS.
     * Không cập nhật kho, giữ lại items/scans để truy vết và tránh rác phiên đang chạy.
     * Trả 409 nếu phiếu đã COMPLETED hoặc CANCELLED.
     */
    AuditSessionResponse cancelSession(UUID sessionId, CancelAuditSessionRequest request);
}
