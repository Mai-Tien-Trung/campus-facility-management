package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.sale.AddSaleTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.sale.CompleteSaleTicketRequest;
import com.capstone.campus_facility_management.dto.request.sale.CreateSaleTicketRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketItemRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketItemRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketRequest;
import com.capstone.campus_facility_management.dto.response.sale.EligibleSaleItemResponse;
import com.capstone.campus_facility_management.dto.response.sale.SaleTicketResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.service.SaleTicketService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/sale-tickets")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class SaleTicketController {

    private final SaleTicketService saleTicketService;

    @PostMapping
    public ResponseEntity<ApiResponse<SaleTicketResponse>> createTicket(
            @Valid @RequestBody CreateSaleTicketRequest request,
            HttpServletRequest httpRequest) {

        UUID adminId = resolveAdminId(httpRequest);
        SaleTicketResponse result = saleTicketService.createTicket(request, adminId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(result, "Phiếu bán tạo thành công."));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<SaleTicketResponse>>> getTickets(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) SaleTicketStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<SaleTicketResponse> result = saleTicketService.getTickets(keyword, status, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Danh sách phiếu bán."));
    }

    @GetMapping("/eligible-items")
    public ResponseEntity<ApiResponse<Page<EligibleSaleItemResponse>>> getEligibleItems(
            @RequestParam(required = false, defaultValue = "BY_SERIAL") ManagementType managementType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        Page<EligibleSaleItemResponse> result =
                saleTicketService.getEligibleItems(managementType, keyword, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Danh sách thiết bị chờ bán."));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SaleTicketResponse>> getTicketDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(
                ApiResponse.ok(saleTicketService.getTicketDetail(id), "Chi tiết phiếu bán."));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<SaleTicketResponse>> updateTicket(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSaleTicketRequest request) {

        return ResponseEntity.ok(
                ApiResponse.ok(saleTicketService.updateTicket(id, request),
                        "Đã cập nhật phiếu bán."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTicket(@PathVariable UUID id) {
        saleTicketService.deleteTicket(id);
        return ResponseEntity.ok(ApiResponse.ok(null, "Đã xóa phiếu bán."));
    }

    @PostMapping("/{id}/items")
    public ResponseEntity<ApiResponse<SaleTicketResponse>> addItems(
            @PathVariable UUID id,
            @Valid @RequestBody AddSaleTicketItemsRequest request) {

        return ResponseEntity.ok(
                ApiResponse.ok(saleTicketService.addItems(id, request),
                        "Đã thêm thiết bị vào phiếu bán."));
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public ResponseEntity<ApiResponse<SaleTicketResponse>> removeItem(
            @PathVariable UUID id,
            @PathVariable UUID itemId) {

        return ResponseEntity.ok(
                ApiResponse.ok(saleTicketService.removeItem(id, itemId),
                        "Đã xóa thiết bị khỏi phiếu bán."));
    }

    @PatchMapping("/{id}/items/{itemId}")
    public ResponseEntity<ApiResponse<SaleTicketResponse>> updateItem(
            @PathVariable UUID id,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateSaleTicketItemRequest request) {

        return ResponseEntity.ok(
                ApiResponse.ok(saleTicketService.updateItem(id, itemId, request),
                        "Đã cập nhật giá dòng."));
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<ApiResponse<SaleTicketResponse>> completeTicket(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid CompleteSaleTicketRequest request,
            HttpServletRequest httpRequest) {

        UUID adminId = resolveAdminId(httpRequest);
        return ResponseEntity.ok(
                ApiResponse.ok(saleTicketService.completeTicket(id, request, adminId),
                        "Đã hoàn tất phiếu bán."));
    }

    private UUID resolveAdminId(HttpServletRequest httpRequest) {
        Object attr = httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (!(attr instanceof UUID adminId)) {
            throw new BadRequestException("Không xác định được admin từ JWT.");
        }
        return adminId;
    }
}
