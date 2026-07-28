package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface VenueBookingService {
    VenueBookingResponse createBooking(String email, VenueBookingCreateRequest request);

    /**
     * Lấy danh sách booking ACTIVE (status=CONFIRMED, endTime > now) — public cho calendar view.
     */
    List<VenueBookingResponse> getActiveBookings();

    VenueBookingResponse getActiveBookingByVenueId(Integer venueId);

    /**
     * Check in a venue booking.
     * Only the booking owner can check in, and only confirmed bookings are allowed.
     */
    VenueBookingResponse checkInBooking(String email, Integer bookingId);


    /**
     * Checkout booking — chuyển status sang COMPLETED.
     * Chỉ chủ booking hoặc admin mới được checkout.
     */
    VenueBookingResponse checkoutBooking(String email, Integer bookingId);

    /**
     * Lấy tất cả booking sessions (admin) — không filter thời gian, sort createdAt DESC.
     */
    Page<VenueBookingResponse> getAllBookingSessions(
            VenueBookingStatus status,
            int page,
            int size
    );

    // ─── Mới bổ sung (2026-06-08) ─────────────────────────────────────────────

    /**
     * Lấy booking của user hiện tại (lấy email từ JWT), phân trang + lọc status optional.
     *
     * @param email  email user lấy từ {@code Authentication.getName()}
     * @param status filter theo status (null = tất cả)
     * @param page   trang bắt đầu từ 0
     * @param size   số item / trang
     */
    Page<VenueBookingResponse> getMyBookings(String email, VenueBookingStatus status, int page, int size);

    /**
     * Lấy chi tiết 1 booking theo ID.
     * User thường chỉ xem được booking của mình; admin xem được tất cả.
     *
     * @throws com.capstone.campus_facility_management.exception.AccessDeniedException nếu không có quyền
     * @throws com.capstone.campus_facility_management.exception.ResourceNotFoundException nếu không tìm thấy
     */
    VenueBookingResponse getBookingById(String email, boolean isAdmin, Integer id);

    /**
     * Hủy booking — chỉ cho phép trong vòng {@code CANCEL_WINDOW_HOURS} kể từ createdAt
     * và chỉ chủ booking mới được hủy.
     *
     * @param email email chủ booking (từ JWT)
     * @param id    booking id
     * @return booking sau khi hủy (status = CANCELLED)
     */
    VenueBookingResponse cancelBooking(String email, Integer id);

    /**
     * Lấy lịch đặt phòng (chỉ status=CONFIRMED) của 1 venue trong khoảng thời gian.
     * Dùng cho trang chi tiết phòng.
     */
    List<VenueBookingResponse> getVenueSchedule(Integer venueId, Instant from, Instant to);

    /**
     * Calendar schedule for one venue across an optional set of statuses.
     * If {@code statuses} is null or empty, returns across all statuses
     * (CONFIRMED, CANCELLED, COMPLETED, NO_SHOW) so FE can colour them
     * differently without multiple round-trips.
     *
     * <p>Backs {@code GET /api/v1/venue-bookings/{venueId}/schedule}.</p>
     */
    List<VenueBookingResponse> getVenueScheduleByStatuses(
            Integer venueId,
            Instant from,
            Instant to,
            Collection<VenueBookingStatus> statuses
    );

    /**
     * Global calendar: every booking in the time window, optionally filtered by status.
     * Backs {@code GET /api/v1/venue-bookings/sessions/calendar}.
     *
     * <p><b>Note:</b> mounted at {@code /sessions/calendar} (not {@code /sessions})
     * to avoid clashing with the pre-existing {@code GET /venue-bookings/sessions}
     * admin/paginated endpoint, which returns {@code Page<VenueBookingResponse>}
     * with {@code ?page=&size=} rather than {@code ?from=&to=}.</p>
     */
    List<VenueBookingResponse> getSessionsInRange(
            Instant from,
            Instant to,
            Collection<VenueBookingStatus> statuses
    );

    /**
     * Delete (admin) a venue booking by id.
     * This implementation performs a soft delete by setting status = CANCELLED.
     *
     * @param bookingId id of the booking to delete
     */
    void deleteBooking(Integer bookingId);

    VenueBookingResponse updateBooking(String email, Integer bookingId, VenueBookingUpdateRequest request);


}
