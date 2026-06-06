package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.CreateAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.ScanSkuRequest;
import com.capstone.campus_facility_management.dto.request.UpdateItemQuantityRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionDetailResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionItemResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionResponse;
import com.capstone.campus_facility_management.service.AuditSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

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

    // ── A6: POST /api/v1/audit-sessions/{id}/complete ────────────────────────
    @PostMapping("/api/v1/audit-sessions/{id}/complete")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AuditSessionResponse>> completeSession(
            @PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(auditSessionService.completeSession(id),
                        "Phiếu kiểm kê hoàn thành, kho đã được cập nhật."));
    }
}
