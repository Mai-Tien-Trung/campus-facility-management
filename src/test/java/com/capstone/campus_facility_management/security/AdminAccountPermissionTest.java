package com.capstone.campus_facility_management.security;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAccountPermissionTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AdminAccountPermission permission;

    @Test
    void activeSuperAdminCanManageAccounts() {
        User user = User.builder()
                .email("admin@fpt.edu.vn")
                .passwordHash("hash")
                .role("admin")
                .isActive(true)
                .isSuperAdmin(true)
                .build();
        when(userRepository.findByEmail("admin@fpt.edu.vn")).thenReturn(Optional.of(user));

        assertTrue(permission.isSuperAdmin(
                UsernamePasswordAuthenticationToken.authenticated(
                        "admin@fpt.edu.vn", null, java.util.List.of())));
    }

    @Test
    void subAdminCannotManageAccounts() {
        User user = User.builder()
                .email("sub.admin@fpt.edu.vn")
                .passwordHash("hash")
                .role("admin")
                .isActive(true)
                .isSuperAdmin(false)
                .build();
        when(userRepository.findByEmail("sub.admin@fpt.edu.vn")).thenReturn(Optional.of(user));

        assertFalse(permission.isSuperAdmin(
                UsernamePasswordAuthenticationToken.authenticated(
                        "sub.admin@fpt.edu.vn", null, java.util.List.of())));
    }

    @Test
    void userCannotGainPermissionFromInvalidFlagCombination() {
        User user = User.builder()
                .email("user@fpt.edu.vn")
                .passwordHash("hash")
                .role("user")
                .isActive(true)
                .isSuperAdmin(true)
                .build();
        when(userRepository.findByEmail("user@fpt.edu.vn")).thenReturn(Optional.of(user));

        assertFalse(permission.isSuperAdmin(
                UsernamePasswordAuthenticationToken.authenticated(
                        "user@fpt.edu.vn", null, java.util.List.of())));
    }
}
