package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.request.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.Venue;
import org.springframework.data.domain.Page;

import java.time.Instant;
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
     * Delete (admin) a venue booking by id.
     * This implementation performs a soft delete by setting status = CANCELLED.
     *
     * @param bookingId id of the booking to delete
     */
    void deleteBooking(Integer bookingId);

    VenueBookingResponse updateBooking(String email, Integer bookingId, VenueBookingUpdateRequest request);


}
