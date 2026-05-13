package com.capstone.campus_facility_management.service;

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
}
