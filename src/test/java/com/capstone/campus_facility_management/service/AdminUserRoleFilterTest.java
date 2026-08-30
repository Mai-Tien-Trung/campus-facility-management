package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.AdminUserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserRoleFilterTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CloudinaryService cloudinaryService;
    @Mock private EmailService emailService;

    @InjectMocks
    private AdminUserServiceImpl service;

    @Test
    void normalizesAdminRoleBeforeRepositoryQuery() {
        when(userRepository.searchUsersPage(
                eq(""), eq("all"), eq(null), eq(null), eq("admin"), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.searchUsersPage("", "all", null, null, "ADMIN", 0, 20, "fullName,asc");

        verify(userRepository).searchUsersPage(
                eq(""), eq("all"), eq(null), eq(null), eq("admin"), any(Pageable.class));
    }
}
