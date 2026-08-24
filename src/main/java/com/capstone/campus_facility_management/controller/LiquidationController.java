package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.sale.LiquidationRecordResponse;
import com.capstone.campus_facility_management.dto.response.sale.PendingQuantityLiquidationResponse;
import com.capstone.campus_facility_management.dto.response.sale.PendingSerialLiquidationResponse;
import com.capstone.campus_facility_management.service.LiquidationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/v1/admin/liquidation")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class LiquidationController {

    private final LiquidationService liquidationService;

    @GetMapping("/pending-serial")
    public ResponseEntity<ApiResponse<Page<PendingSerialLiquidationResponse>>> getPendingSerial(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(ApiResponse.ok(
                liquidationService.getPendingSerial(keyword, pageable),
                "Danh sách SKU chờ bán."));
    }

    @GetMapping("/pending-quantity")
    public ResponseEntity<ApiResponse<Page<PendingQuantityLiquidationResponse>>> getPendingQuantity(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(ApiResponse.ok(
                liquidationService.getPendingQuantity(keyword, pageable),
                "Danh sách thiết bị số lượng chờ bán."));
    }

    @GetMapping("/records")
    public ResponseEntity<ApiResponse<Page<LiquidationRecordResponse>>> getRecords(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(ApiResponse.ok(
                liquidationService.getRecords(keyword, from, to, pageable),
                "Lịch sử bán/thanh lý."));
    }
}
