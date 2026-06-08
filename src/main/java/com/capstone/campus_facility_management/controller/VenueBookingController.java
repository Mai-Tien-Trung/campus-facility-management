package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;
import com.capstone.campus_facility_management.service.VenueBookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/venue-bookings")
@RequiredArgsConstructor
public class VenueBookingController {

    private final VenueBookingService venueBookingService;

    @PostMapping("/create")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> createBooking(
            @Valid @RequestBody VenueBookingCreateRequest request,
            Authentication authentication
    ) {
        String email = authentication.getName();

        VenueBookingResponse response = venueBookingService.createBooking(email, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Venue booking confirmed successfully."));
    }

    @GetMapping("/active")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getActiveBookings() {
        return ResponseEntity.ok(
                ApiResponse.ok(venueBookingService.getActiveBookings(), "Active venue bookings retrieved successfully.")
        );
    }

    @PostMapping("/{id}/checkout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> checkoutBooking(
            @PathVariable("id") Integer id,
            Authentication authentication
    ) {
        String email = authentication.getName();

        VenueBookingResponse response = venueBookingService.checkoutBooking(email, id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking checked out successfully."));
    }

    @GetMapping("/sessions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getAllBookingSessions() {
        return ResponseEntity.ok(
                ApiResponse.ok(venueBookingService.getAllBookingSessions(), "All booking sessions retrieved successfully.")
        );
    }

    // ─── Mới bổ sung (2026-06-08) ─────────────────────────────────────────────
    // NOTE: literal paths (/my) phải đặt TRƯỚC path variable (/{id}) để Spring MVC
    // không bind "my" thành Integer id.

    /**
     * Lấy danh sách booking của user hiện tại (lấy email từ JWT).
     *
     * <p>Query params (tất cả optional):
     * <ul>
     *   <li>{@code status} — filter theo trạng thái (CONFIRMED, CANCELLED, COMPLETED)</li>
     *   <li>{@code page}   — trang bắt đầu từ 0 (default 0)</li>
     *   <li>{@code size}   — số item / trang (default 10, max 100)</li>
     * </ul>
     * </p>
     */
    @GetMapping("/my")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Page<VenueBookingResponse>>> getMyBookings(
            @RequestParam(required = false) VenueBookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication
    ) {
        String email = authentication.getName();
        Page<VenueBookingResponse> result = venueBookingService.getMyBookings(email, status, page, size);
        return ResponseEntity.ok(ApiResponse.ok(result, "My venue bookings retrieved successfully."));
    }

    /**
     * Lấy chi tiết 1 booking theo ID.
     * User thường chỉ xem được booking của mình; admin xem được tất cả.
     */
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> getBookingById(
            @PathVariable("id") Integer id,
            Authentication authentication
    ) {
        String email = authentication.getName();
        boolean isAdmin = isAdmin(authentication);
        VenueBookingResponse response = venueBookingService.getBookingById(email, isAdmin, id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking retrieved successfully."));
    }

    /**
     * Hủy booking — chỉ cho phép trong vòng 2h kể từ createdAt
     * (xem {@code app.booking.cancel-window-hours} trong application.properties).
     */
    @PutMapping("/{id}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> cancelBooking(
            @PathVariable("id") Integer id,
            Authentication authentication
    ) {
        String email = authentication.getName();
        VenueBookingResponse response = venueBookingService.cancelBooking(email, id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking cancelled successfully."));
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    /**
     * Check xem user hiện tại có role ADMIN không.
     * Spring Security lưu role trong GrantedAuthority — tên thường là "ROLE_ADMIN" (theo
     * hasRole) hoặc "ADMIN" (theo hasAuthority). Ta check cả 2 pattern để tương thích
     * với mọi cấu hình SecurityConfig trong project.
     */
    private boolean isAdmin(Authentication authentication) {
        if (authentication == null) return false;
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String role = authority.getAuthority();
            if ("ADMIN".equals(role) || "ROLE_ADMIN".equals(role)) return true;
        }
        return false;
    }
}
