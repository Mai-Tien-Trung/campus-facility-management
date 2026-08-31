package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.VenueBooking;

/**
 * In-app + SSE cho nghiệp vụ sảnh: đặt mới và yêu cầu gia hạn.
 * Gửi tới toàn bộ admin đang active — không đụng workflow mượn thiết bị.
 */
public interface VenueInAppNotificationService {

    /** Có đặt sảnh mới (auto-CONFIRMED). */
    void notifyAdminsNewBooking(VenueBooking booking);

    /** Có yêu cầu gia hạn sảnh PENDING. */
    void notifyAdminsNewExtension(BookingExtensionRequest extension);

    /** Quyết định gia hạn — gửi cho giảng viên chủ đơn. */
    void notifyRequesterExtensionDecision(BookingExtensionRequest extension, boolean approved);

    /** Xác định vắng mặt — gửi cho giảng viên chủ đơn. */
    void notifyRequesterNoShow(VenueBooking booking);
}
