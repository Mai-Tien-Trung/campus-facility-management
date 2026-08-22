package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionRequestDto;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.service.EquipmentSuggestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/venue-bookings")
@RequiredArgsConstructor
public class VenueBookingController {

    private final VenueBookingService venueBookingService;
    private final BookingExtensionService bookingExtensionService;
    private final EquipmentSuggestionService equipmentSuggestionService;

    /**
     * Tạo booking sảnh.
     * Actor: ADMIN, USER
     */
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

    /**
     * Checkin sảnh.
     * Actor: User
     * Description: User checkin để tránh việc hệ thống chuyển lịch booking sang vắng mặt sau 30p kể từ khi
     * bắt đầu lịch đă đặt trước
     */

    @PostMapping("/{id}/check-in")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> checkInBooking(
            @PathVariable("id") Integer id,
            Authentication authentication
    ) {
        String email = authentication.getName();
        VenueBookingResponse response = venueBookingService.checkInBooking(email, id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking checked in successfully."));
    }

    /**
     * Checkout sảnh.
     * Actor: User
     * Description: User chỉ được checkout sau khi đã check-in; hệ thống vẫn ghi nhận nếu trả sảnh sớm.
     */
    @PostMapping("/{id}/check-out")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> checkoutBooking(
            @PathVariable("id") Integer id,
            Authentication authentication
    ) {
        String email = authentication.getName();

        VenueBookingResponse response = venueBookingService.checkoutBooking(email, id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking checked out successfully."));
    }

    /**
     * Lấy tất cả booking.
     * Actor: ADMIN
     * <p>Query params (tất cả optional):
     * <ul>
     *   <li>{@code status} — filter theo trạng thái (CONFIRMED, CANCELLED, COMPLETED)</li>
     *   <li>{@code page}   — trang bắt đầu từ 0 (default 0)</li>
     *   <li>{@code size}   — số item / trang (default 10, max 100)</li>
     * </ul>
     * </p>
     */

    @GetMapping("/sessions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<VenueBookingResponse>>> getAllBookingSessions(
            @RequestParam(required = false) VenueBookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Page<VenueBookingResponse> result =
                venueBookingService.getAllBookingSessions(status, page, size);

        return ResponseEntity.ok(
                ApiResponse.ok(result, "All venue bookings retrieved successfully.")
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

    // ─── Calendar schedule (FE ticket 2026-07-24) ───────────────────────────────

    /**
     * Per-venue schedule across a time range, used by the calendar view.
     *
     * <p>Query params:</p>
     * <ul>
     *   <li>{@code from}    (required) ISO-8601 lower bound (inclusive)</li>
     *   <li>{@code to}      (required) ISO-8601 upper bound (exclusive)</li>
     *   <li>{@code status}  (optional, repeatable) — filter statuses. If omitted, returns all.</li>
     * </ul>
     *
     * <p>Backs FE hook {@code useScheduleInRange(venues, from, to)} → this endpoint.
     * Order is {@code startTime ASC}.</p>
     *
     * <p><b>FE integration note (2026-07-28, ticket 2026-07-24):</b>
     * FE was originally asked to call {@code GET /venue-bookings/{venueId}/schedule}
     * directly. We mounted the global counterpart at {@code /sessions/calendar}
     * (NOT plain {@code /sessions}) to avoid clashing with the pre-existing
     * admin paginated endpoint. If FE uses a single helper for both per-venue
     * and global calls, the helper must dispatch on the path component.</p>
     */
    @GetMapping("/{venueId}/schedule")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getVenueSchedule(
            @PathVariable("venueId") Integer venueId,
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(name = "status", required = false) Collection<VenueBookingStatus> statuses
    ) {
        List<VenueBookingResponse> result =
                venueBookingService.getVenueScheduleByStatuses(venueId, from, to, statuses);
        return ResponseEntity.ok(ApiResponse.ok(result, "Venue schedule retrieved successfully."));
    }

    /**
     * Global sessions in a time range (all venues), used by the "All bookings" calendar.
     *
     * <p>Path is {@code /sessions/calendar} (not plain {@code /sessions}) to avoid
     * clashing with the pre-existing admin {@code GET /venue-bookings/sessions}
     * which returns {@code Page<VenueBookingResponse>} with {@code ?page=&size=}.</p>
     *
     * <p>Query params:</p>
     * <ul>
     *   <li>{@code from}    (required)</li>
     *   <li>{@code to}      (required)</li>
     *   <li>{@code status}  (optional, repeatable)</li>
     * </ul>
     */
    @GetMapping("/sessions/calendar")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getSessionsInRange(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(name = "status", required = false) Collection<VenueBookingStatus> statuses
    ) {
        List<VenueBookingResponse> result =
                venueBookingService.getSessionsInRange(from, to, statuses);
        return ResponseEntity.ok(ApiResponse.ok(result, "Sessions in range retrieved successfully."));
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

    /**
     * Xoá booking
     * Actor: ADMIN
     * Description: Xoá 1 booking khỏi database.
     * Logic:
     */
    @DeleteMapping("delete-record/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteBooking(@PathVariable("id") Integer id) {
        venueBookingService.deleteBooking(id);
        return ResponseEntity.ok(ApiResponse.ok(null, "Venue booking deleted successfully."));
    }

    /**
     * Lấy booking đang diễn ra của 1 venue
     * Actors: Admin/User
     * Description: Người dùng sẽ nhìn thấy được session đang diễn ra của 1 venue nào đó
     * Usage: trang chi tiết phòng, embed cho dashboard
     */
    @GetMapping("/{venueId}/active-booking")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> getActiveBookingByVenueId(
            @PathVariable Integer venueId) {
        VenueBookingResponse response = venueBookingService.getActiveBookingByVenueId(venueId);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue active booking retrieved successfully."));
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

    @PutMapping("/{id}/update")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> updateBooking(
            @PathVariable("id") Integer id,
            @Valid @RequestBody VenueBookingUpdateRequest request,
            Authentication authentication
    ) {
        String email = authentication.getName();
        VenueBookingResponse response = venueBookingService.updateBooking(email, id, request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking updated successfully."));
    }

    /**
     * Get smart equipment suggestions for a venue based on historical borrow patterns.
     * Ranks equipment by hybrid frequency: venue-global + user-specific boost.
     */
    @GetMapping("/{venueId}/suggested-equipment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<SuggestedEquipmentResponse>>> getSuggestedEquipment(
            @PathVariable Integer venueId,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        UUID userId = (UUID) httpRequest.getAttribute(com.capstone.campus_facility_management.config.JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        List<SuggestedEquipmentResponse> suggestions = equipmentSuggestionService.suggestEquipmentForVenue(venueId, userId);
        return ResponseEntity.ok(
                ApiResponse.ok(suggestions, "Equipment suggestions retrieved successfully.")
        );
    }

    // ─── Extension Request Endpoints ─────────────────────────────────────────────

    /**
     * Submit an extension request for a booking.
     * Actor: User
     */
    @PostMapping("/{id}/extension")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ExtensionRequestResponse>> submitExtensionRequest(
            @PathVariable("id") Integer bookingId,
            @Valid @RequestBody ExtensionRequestDto request,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        UUID userId = (UUID) httpRequest.getAttribute(com.capstone.campus_facility_management.config.JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        ExtensionRequestResponse response = bookingExtensionService.submitExtensionRequest(userId, bookingId, request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Extension request submitted successfully."));
    }

    /**
     * Get extension requests for the current user.
     * Actor: User
     */
    @GetMapping("/{id}/extensions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> getMyExtensionRequests(
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        UUID userId = (UUID) httpRequest.getAttribute(com.capstone.campus_facility_management.config.JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        List<ExtensionRequestResponse> responses = bookingExtensionService.getExtensionRequestsByUser(userId);
        return ResponseEntity.ok(ApiResponse.ok(responses, "Extension requests retrieved successfully."));
    }

    /**
     * Get extension requests for a specific booking.
     * Actor: User (owner of the booking) or ADMIN.
     * Useful for booking-detail page.
     */
    @GetMapping("/{id}/extensions/by-booking")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> getExtensionRequestsByBooking(
            @PathVariable("id") Integer bookingId,
            Authentication authentication
    ) {
        String email = authentication.getName();
        boolean isAdmin = isAdmin(authentication);
        List<ExtensionRequestResponse> responses = bookingExtensionService
                .getExtensionRequestsForBooking(bookingId, email, isAdmin);
        return ResponseEntity.ok(ApiResponse.ok(responses, "Extension requests for booking retrieved successfully."));
    }
}
