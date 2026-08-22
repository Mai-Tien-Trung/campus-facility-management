package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;

import java.util.List;
import java.util.UUID;

public interface BookingExtensionService {

    /**
     * User submits an extension request for their booking.
     */
    ExtensionRequestResponse submitExtensionRequest(UUID userId, Integer bookingId, ExtensionRequestDto request);

    /**
     * Admin approves or rejects an extension request.
     *
     * @param extensionId extension request id
     * @param adminId     id of the admin making the decision (recorded for audit)
     * @param approve     true = approve, false = reject
     * @param decision    required admin note
     */
    ExtensionRequestResponse processExtensionRequest(UUID extensionId, UUID adminId, boolean approve, ExtensionDecisionDto decision);

    /**
     * Get all pending extension requests (admin).
     */
    List<ExtensionRequestResponse> getPendingExtensionRequests();

    /**
     * Get extension history (admin).
     * If status is null, returns all (PENDING + APPROVED + REJECTED).
     * Results are ordered by createdAt DESC (most recent first).
     */
    List<ExtensionRequestResponse> getExtensionHistory(
            com.capstone.campus_facility_management.entity.BookingExtensionRequest.ExtensionStatus status
    );

    /**
     * Get extension decisions made by a specific admin (audit report).
     * If status is null, returns both APPROVED and REJECTED decisions made by that admin.
     * Results are ordered by decidedAt DESC.
     */
    List<ExtensionRequestResponse> getDecisionsByAdmin(
            UUID adminId,
            com.capstone.campus_facility_management.entity.BookingExtensionRequest.ExtensionStatus status
    );

    /**
     * Get extension requests for a specific booking.
     */
    List<ExtensionRequestResponse> getExtensionRequestsByBooking(Integer bookingId);

    /**
     * Get extension requests for a specific booking, enforcing ownership.
     * Regular users can only see extensions for their own bookings; admins see all.
     *
     * @param bookingId booking id
     * @param email     current user email (from JWT)
     * @param isAdmin   whether the caller is admin
     * @throws com.capstone.campus_facility_management.exception.AccessDeniedException if not owner and not admin
     * @throws com.capstone.campus_facility_management.exception.ResourceNotFoundException if booking not found
     */
    List<ExtensionRequestResponse> getExtensionRequestsForBooking(Integer bookingId, String email, boolean isAdmin);

    /**
     * Get extension requests by user.
     */
    List<ExtensionRequestResponse> getExtensionRequestsByUser(UUID userId);

    /**
     * C1 cascade – reject all PENDING extensions for a booking when the booking
     * reaches a terminal state (NO_SHOW / CANCELLED / COMPLETED).
     *
     * @param bookingId the booking whose pending extensions should be rejected
     * @param reason   audit note written into adminNote (use one of the CASCADE_REASON_* constants)
     */
    void rejectPendingExtensions(Integer bookingId, String reason);

    // ─── C1 cascade reason constants ────────────────────────────────────────────
    // Shared so that NO_SHOW / checkout / cancel paths all write a uniform prefix.
    // FE pattern (isCascadeAutoRejected) only matches the prefix, so the suffix
    // can be localised freely.

    String CASCADE_REASON_PREFIX = "Tự động từ chối: ";
    String CASCADE_REASON_NO_SHOW = CASCADE_REASON_PREFIX + "booking đã bị vắng mặt";
    String CASCADE_REASON_CHECKOUT = CASCADE_REASON_PREFIX + "booking đã được checkout";
    String CASCADE_REASON_AUTO_COMPLETION = CASCADE_REASON_PREFIX + "booking đã tự hoàn thành khi hết giờ";
    String CASCADE_REASON_CANCEL = CASCADE_REASON_PREFIX + "booking đã bị hủy";
}
