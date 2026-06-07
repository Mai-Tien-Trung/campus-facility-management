package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;

import java.util.Map;

public interface EmailService {

    /**
     * Gửi email thông báo tài khoản vừa được tạo bởi Admin.
     *
     * @param toEmail  email người nhận (giảng viên)
     * @param loginUrl URL trang đăng nhập frontend
     */
    void sendAccountCreated(String toEmail, String loginUrl);

    /**
     * Gửi email thông báo Admin đã reset mật khẩu về mặc định.
     *
     * @param toEmail  email người nhận
     * @param loginUrl URL trang đăng nhập frontend
     */
    void sendPasswordResetByAdmin(String toEmail, String loginUrl);

    /**
     * Gửi email workflow đơn mượn. Template + subject lấy từ {@link BorrowEmailType}.
     *
     * @param type     loại email (xác định template + subject)
     * @param toEmail  email người nhận
     * @param model    biến truyền vào template Thymeleaf
     */
    void sendBorrowEmail(BorrowEmailType type, String toEmail, Map<String, Object> model);

    /**
     * Gửi email kèm link đặt lại mật khẩu khi người dùng yêu cầu quên mật khẩu.
     *
     * @param toEmail  email người nhận
     * @param resetUrl link đặt lại mật khẩu chứa token
     */
    void sendPasswordResetLink(String toEmail, String resetUrl);
}
