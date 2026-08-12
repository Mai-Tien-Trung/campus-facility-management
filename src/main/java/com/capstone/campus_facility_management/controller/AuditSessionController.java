package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.AuditScanResult;
import com.capstone.campus_facility_management.dto.request.CancelAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.CompleteAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.CreateAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.ScanSkuRequest;
import com.capstone.campus_facility_management.dto.request.UpdateItemQuantityRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionDetailResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionItemResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionReportResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionScanResultResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionScanSummaryResponse;
import com.capstone.campus_facility_management.service.AuditSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AuditSessionController {

    private final AuditSessionService auditSessionService;

    // ── A1: POST /api/v1/audit-sessions ──────────────────────────────────────
    @PostMapping("/api/v1/audit-sessions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionResponse>> createSession(
            @Valid @RequestBody CreateAuditSessionRequest request) {
        AuditSessionResponse response = auditSessionService.createSession(request);
        return ResponseEntity.status(201)
                .body(ApiResponse.ok(response, "Phiếu kiểm kê tạo thành công."));
    }


    // ── A2: GET /api/v1/audit-sessions ───────────────────────────────────────
    @GetMapping("/api/v1/audit-sessions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<AuditSessionResponse>>> getAllSessions(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.getAllSessions(pageable),
                        "Danh sách phiếu kiểm kê."));
    }

    // ── A3: GET /api/v1/audit-sessions/{id} ──────────────────────────────────
    @GetMapping("/api/v1/audit-sessions/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionDetailResponse>> getSessionDetail(
            @PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.getSessionDetail(id),
                        "Chi tiết phiếu kiểm kê."));
    }

    // ── A4: POST /api/v1/audit-sessions/{id}/scan ────────────────────────────
    @PostMapping("/api/v1/audit-sessions/{id}/scan")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionItemResponse>> scanSku(
            @PathVariable UUID id,
            @Valid @RequestBody ScanSkuRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.scanSku(id, request),
                        "Quét barcode thành công."));
    }

    // ── A5: PATCH /api/v1/audit-sessions/{id}/items/{itemId}/quantity ─────────
    @PatchMapping("/api/v1/audit-sessions/{id}/items/{itemId}/quantity")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionItemResponse>> updateItemQuantity(
            @PathVariable UUID id,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateItemQuantityRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.updateItemQuantity(id, itemId, request),
                        "Cập nhật số lượng thành công."));
    }

    // ── A6: GET /api/v1/audit-sessions/{id}/scan-template/export ─────────────
    @GetMapping("/api/v1/audit-sessions/{id}/scan-template/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportScanTemplate(@PathVariable UUID id) {
        byte[] xlsx = auditSessionService.exportScanTemplate(id);
        String filename = "mau_scan_kiem_ke_" + id + ".xlsx";

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(xlsx);
    }

    // ── A7: POST /api/v1/audit-sessions/{id}/scans/import ───────────────────
    @PostMapping(value = "/api/v1/audit-sessions/{id}/scans/import",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionScanSummaryResponse>> importBatchLabelScans(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.importBatchLabelScans(id, file),
                        "Import kết quả scan kiểm kê thành công."));
    }

    // ── A7.1: GET /api/v1/audit-sessions/{id}/scan-summary ──────────────────
    @GetMapping("/api/v1/audit-sessions/{id}/scan-summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionScanSummaryResponse>> getScanSummary(
            @PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.getScanSummary(id),
                        "Tổng hợp kết quả scan kiểm kê."));
    }

    // ── A7.2: GET /api/v1/audit-sessions/{id}/scan-results ──────────────────
    @GetMapping("/api/v1/audit-sessions/{id}/scan-results")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<AuditSessionScanResultResponse>>> getScanResults(
            @PathVariable UUID id,
            @RequestParam(required = false) AuditScanResult status,
            @PageableDefault(size = 50) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.getScanResults(id, status, pageable),
                        "Chi tiết kết quả scan mã tem."));
    }

    // ── A7.3: GET /api/v1/audit-sessions/{id}/report ───────────────────────
    @GetMapping("/api/v1/audit-sessions/{id}/report")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionReportResponse>> getAuditReport(
            @PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.getAuditReport(id),
                        "Báo cáo tổng hợp phiên kiểm kê."));
    }

    // ── A8: POST /api/v1/audit-sessions/{id}/complete ────────────────────────
    @PostMapping("/api/v1/audit-sessions/{id}/complete")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionResponse>> completeSession(
            @PathVariable UUID id,
            @RequestBody(required = false) CompleteAuditSessionRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.completeSession(id, request),
                        "Phiếu kiểm kê hoàn thành, kho đã được cập nhật."));
    }

    // ── A9: POST /api/v1/audit-sessions/{id}/cancel ─────────────────────────
    @PostMapping("/api/v1/audit-sessions/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionResponse>> cancelSession(
            @PathVariable UUID id,
            @RequestBody(required = false) CancelAuditSessionRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.cancelSession(id, request),
                        "Phiếu kiểm kê đã được hủy."));
    }
}
