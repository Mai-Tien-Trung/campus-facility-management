package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.ScanSkuRequest;
import com.capstone.campus_facility_management.dto.request.UpdateItemQuantityRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionDetailResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionItemResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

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
     * null = xóa số đã nhập (bỏ qua khi complete).
     * Trả 409 nếu phiếu đã COMPLETED.
     */
    AuditSessionItemResponse updateItemQuantity(UUID sessionId, UUID itemId,
                                                UpdateItemQuantityRequest request);

    /**
     * A6 — Submit phiếu → COMPLETED, cập nhật kho cho các thiết bị có chênh lệch.
     * BY_QUANTITY: bỏ qua nếu countedQuantity = null hoặc delta = 0.
     * BY_SERIAL: (is_found IS NULL OR false) AND isAutoConfirmed = false → đánh dấu LOST.
     * Trả 409 nếu phiếu đã COMPLETED.
     */
    AuditSessionResponse completeSession(UUID sessionId);
}
