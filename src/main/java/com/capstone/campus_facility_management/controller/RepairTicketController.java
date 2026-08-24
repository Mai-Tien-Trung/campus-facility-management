package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.repair.CreateRepairTicketRequest;
import com.capstone.campus_facility_management.dto.request.repair.UpdateRepairTicketItemResultRequest;
import com.capstone.campus_facility_management.dto.request.repair.UpdateRepairTicketRequest;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import com.capstone.campus_facility_management.dto.response.repair.RepairTicketResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.service.RepairTicketService;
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
@RequestMapping("/api/v1/admin/repair-tickets")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class RepairTicketController {

    private final RepairTicketService repairTicketService;

    @PostMapping
    public ResponseEntity<ApiResponse<RepairTicketResponse>> createTicket(
            @Valid @RequestBody CreateRepairTicketRequest request,
            HttpServletRequest httpRequest) {

        UUID adminId = resolveAdminId(httpRequest);
        RepairTicketResponse result = repairTicketService.createTicket(request, adminId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(result, "Phiếu sửa chữa tạo thành công."));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<RepairTicketResponse>>> getTickets(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RepairTicketResponse> result = repairTicketService.getTickets(keyword, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Danh sách phiếu sửa chữa."));
    }

    /**
     * Mục đủ điều kiện thêm vào phiếu.
     * {@code managementType=BY_SERIAL} (mặc định) → SKU DAMAGED;
     * {@code managementType=BY_QUANTITY} → thiết bị theo số lượng.
     */
    @GetMapping("/eligible-items")
    public ResponseEntity<ApiResponse<Page<EligibleRepairItemResponse>>> getEligibleItems(
            @RequestParam(required = false, defaultValue = "BY_SERIAL") ManagementType managementType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        Page<EligibleRepairItemResponse> result =
                repairTicketService.getEligibleItems(managementType, keyword, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Danh sách thiết bị đủ điều kiện."));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RepairTicketResponse>> getTicketDetail(
            @PathVariable UUID id) {

        return ResponseEntity.ok(
                ApiResponse.ok(repairTicketService.getTicketDetail(id),
                        "Chi tiết phiếu sửa chữa."));
    }

    @PostMapping("/{id}/items")
    public ResponseEntity<ApiResponse<RepairTicketResponse>> addItems(
            @PathVariable UUID id,
            @Valid @RequestBody AddRepairTicketItemsRequest request) {

        return ResponseEntity.ok(
                ApiResponse.ok(repairTicketService.addItems(id, request),
                        "Đã thêm thiết bị vào phiếu sửa chữa."));
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public ResponseEntity<ApiResponse<RepairTicketResponse>> removeItem(
            @PathVariable UUID id,
            @PathVariable UUID itemId) {

        return ResponseEntity.ok(
                ApiResponse.ok(repairTicketService.removeItem(id, itemId),
                        "Đã xóa thiết bị khỏi phiếu sửa chữa."));
    }

    /**
     * Cập nhật tên và ghi chú phiếu (chỉ OPEN).
     */
    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<RepairTicketResponse>> updateTicket(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateRepairTicketRequest request) {

        return ResponseEntity.ok(
                ApiResponse.ok(repairTicketService.updateTicket(id, request),
                        "Đã cập nhật phiếu sửa chữa."));
    }

    /**
     * Xóa phiếu sửa chữa (soft delete, chỉ OPEN).
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTicket(@PathVariable UUID id) {
        repairTicketService.deleteTicket(id);
        return ResponseEntity.ok(ApiResponse.ok(null, "Đã xóa phiếu sửa chữa."));
    }

    /**
     * Bắt đầu sửa chữa: OPEN → IN_REPAIR.
     * BY_SERIAL: DAMAGED → MAINTENANCE. BY_QUANTITY: validate damagedQty only.
     */
    @PostMapping("/{id}/start")
    public ResponseEntity<ApiResponse<RepairTicketResponse>> startRepair(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {

        UUID adminId = resolveAdminId(httpRequest);
        return ResponseEntity.ok(
                ApiResponse.ok(repairTicketService.startRepair(id, adminId),
                        "Đã bắt đầu sửa chữa."));
    }

    /**
     * Ghi kết quả sửa chữa cho một dòng (BY_SERIAL / BY_QUANTITY).
     * REPAIRED → AVAILABLE; UNREPAIRABLE → FOR_SALE. Auto-close khi đủ dòng terminal.
     */
    @PatchMapping("/{id}/items/{itemId}/result")
    public ResponseEntity<ApiResponse<RepairTicketResponse>> updateItemResult(
            @PathVariable UUID id,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateRepairTicketItemResultRequest request,
            HttpServletRequest httpRequest) {

        UUID adminId = resolveAdminId(httpRequest);
        return ResponseEntity.ok(
                ApiResponse.ok(
                        repairTicketService.updateRepairItemResult(id, itemId, request, adminId),
                        "Đã cập nhật kết quả sửa chữa."));
    }

    private UUID resolveAdminId(HttpServletRequest httpRequest) {
        Object attr = httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (!(attr instanceof UUID adminId)) {
            throw new BadRequestException("Không xác định được admin từ JWT.");
        }
        return adminId;
    }
}
