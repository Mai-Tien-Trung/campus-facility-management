package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.common.enums.VenueEmailType;

import java.util.Map;

public interface EmailService {

    // ... existing methods ...
    void sendAccountCreated(String toEmail, String loginUrl);
    void sendPasswordResetByAdmin(String toEmail, String loginUrl);
    void sendBorrowEmail(BorrowEmailType type, String toEmail, Map<String, Object> model);
    void sendPasswordResetLink(String toEmail, String resetUrl);

    /**
     * Gửi email workflow đặt phòng. Template + subject lấy từ {@link VenueEmailType}.
     *
     * @param type    loại email (xác định template + subject)
     * @param toEmail email người nhận
     * @param model   biến truyền vào template Thymeleaf
     */
    void sendVenueBookingEmail(VenueEmailType type, String toEmail, Map<String, Object> model);
}
