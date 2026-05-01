package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.CreateAuditRequest;
import com.capstone.campus_facility_management.dto.response.AuditResponse;
import com.capstone.campus_facility_management.service.EquipmentAuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class EquipmentAuditController {

        private final EquipmentAuditService auditService;

        // ── API #22: GET /api/v1/equipments/audits ────────────────────────────
        @GetMapping("/api/v1/equipments/audits")
        @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<ApiResponse<Page<AuditResponse>>> getAllAudits(
                        @PageableDefault(size = 10) Pageable pageable) {
                return ResponseEntity.ok(
                                ApiResponse.ok(auditService.getAllAudits(pageable),
                                                "Audit history retrieved successfully."));
        }

        // ── API #23: GET /api/v1/equipments/{id}/audits ───────────────────────
        @GetMapping("/api/v1/equipments/{id}/audits")
        @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<ApiResponse<List<AuditResponse>>> getAuditsByEquipment(
                        @PathVariable UUID id) {
                return ResponseEntity.ok(
                                ApiResponse.ok(auditService.getAuditsByEquipment(id),
                                                "Equipment audit history retrieved successfully."));
        }

        // ── API #24: POST /api/v1/equipments/audits ───────────────────────────
        @PostMapping("/api/v1/equipments/audits")
        @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<ApiResponse<AuditResponse>> createAudit(
                        @Valid @RequestBody CreateAuditRequest request) {
                AuditResponse response = auditService.createAudit(request);
                return ResponseEntity.status(201)
                                .body(ApiResponse.ok(response, "Audit record created successfully."));
        }
}
