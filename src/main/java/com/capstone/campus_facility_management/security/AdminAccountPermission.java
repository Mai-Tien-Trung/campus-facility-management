package com.capstone.campus_facility_management.security;

import com.capstone.campus_facility_management.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra quyền quản lý tài khoản từ dữ liệu hiện hành trong DB.
 * Không tin cờ do frontend gửi lên và không phụ thuộc vào JWT cũ sau khi quyền
 * của Admin vừa bị thay đổi.
 */
@Component("adminAccountPermission")
@RequiredArgsConstructor
public class AdminAccountPermission {

    private final UserRepository userRepository;

    public boolean isSuperAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        return userRepository.findByEmail(authentication.getName())
                .filter(user -> user.isActive())
                .filter(user -> "admin".equalsIgnoreCase(user.getRole()))
                .map(user -> user.isSuperAdmin())
                .orElse(false);
    }
}
