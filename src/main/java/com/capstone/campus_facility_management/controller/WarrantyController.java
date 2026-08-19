package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import com.capstone.campus_facility_management.dto.request.WarrantyFilter;
import com.capstone.campus_facility_management.dto.response.WarrantyItemResponse;
import com.capstone.campus_facility_management.dto.response.WarrantySummaryResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.service.WarrantyService;
import com.capstone.campus_facility_management.utils.WarrantyMonthRange;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/warranties")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class WarrantyController {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter FILENAME_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd_MM_yyyy");

    private final WarrantyService warrantyService;

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<WarrantySummaryResponse>> getSummary(
            @RequestParam(defaultValue = "30") int expiringWithinDays) {
        return ResponseEntity.ok(ApiResponse.ok(
                warrantyService.getSummary(expiringWithinDays),
                "Warranty summary retrieved successfully."));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<WarrantyItemResponse>>> getWarranties(
            @RequestParam(defaultValue = "BATCH") WarrantyViewMode viewMode,
            @RequestParam(required = false) WarrantyStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyFrom,
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyTo,
            @RequestParam(required = false) UUID equipmentId,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId,
            @RequestParam(required = false) ManagementType managementType,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) String supplier,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "30") int expiringWithinDays,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "warrantyExpiresAt,asc") String sort) {
        validatePage(page, size);
        WarrantyFilter filter = buildFilter(
                viewMode, status, warrantyFrom, warrantyTo, equipmentId, categoryId,
                brandId, managementType, batchId, supplier, keyword, expiringWithinDays);

        return ResponseEntity.ok(ApiResponse.ok(
                warrantyService.getWarranties(filter, PageRequest.of(page, size, parseSort(sort))),
                "Warranties retrieved successfully."));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportWarranties(
            @RequestParam(defaultValue = "BATCH") WarrantyViewMode viewMode,
            @RequestParam(required = false) WarrantyStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyFrom,
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "MM/yyyy") YearMonth warrantyTo,
            @RequestParam(required = false) UUID equipmentId,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId,
            @RequestParam(required = false) ManagementType managementType,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) String supplier,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "30") int expiringWithinDays) {
        WarrantyFilter filter = buildFilter(
                viewMode, status, warrantyFrom, warrantyTo, equipmentId, categoryId,
                brandId, managementType, batchId, supplier, keyword, expiringWithinDays);
        byte[] csv = warrantyService.exportWarranties(filter);
        String filename = "bao_hanh_" + LocalDate.now(VIETNAM_ZONE).format(FILENAME_DATE_FORMATTER) + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    private WarrantyFilter buildFilter(
            WarrantyViewMode viewMode,
            WarrantyStatus status,
            YearMonth warrantyFrom,
            YearMonth warrantyTo,
            UUID equipmentId,
            UUID categoryId,
            UUID brandId,
            ManagementType managementType,
            UUID batchId,
            String supplier,
            String keyword,
            int expiringWithinDays) {
        WarrantyMonthRange range = WarrantyMonthRange.of(warrantyFrom, warrantyTo);
        return WarrantyFilter.builder()
                .viewMode(viewMode)
                .status(status)
                .warrantyFrom(range.from())
                .warrantyTo(range.to())
                .equipmentId(equipmentId)
                .categoryId(categoryId)
                .brandId(brandId)
                .managementType(managementType)
                .batchId(batchId)
                .supplier(supplier)
                .keyword(keyword)
                .expiringWithinDays(expiringWithinDays)
                .build();
    }

    private Sort parseSort(String value) {
        String[] parts = value.split(",", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new BadRequestException("sort must use field,direction format.");
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            if (!parts[1].equalsIgnoreCase("asc") && !parts[1].equalsIgnoreCase("desc")) {
                throw new BadRequestException("sort direction must be asc or desc.");
            }
            direction = Sort.Direction.fromString(parts[1]);
        }
        return Sort.by(direction, parts[0]);
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page must be greater than or equal to 0.");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("size must be between 1 and 100.");
        }
    }
}
