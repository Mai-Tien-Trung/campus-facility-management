package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.AdminUserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserLastSuperAdminTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CloudinaryService cloudinaryService;
    @Mock private EmailService emailService;

    @InjectMocks
    private AdminUserServiceImpl service;

    @Test
    void cannotLockLastActiveSuperAdmin() {
        UUID id = UUID.randomUUID();
        User user = User.builder()
                .email("admin@fpt.edu.vn")
                .passwordHash("hash")
                .role("admin")
                .isActive(true)
                .isSuperAdmin(true)
                .build();
        user.setId(id);

        when(userRepository.findById(id)).thenReturn(Optional.of(user));
        when(userRepository.countByRoleIgnoreCaseAndIsSuperAdminTrueAndIsActiveTrue("admin"))
                .thenReturn(1L);

        assertThrows(BadRequestException.class, () -> service.toggleActive(id));
        verify(userRepository, never()).save(user);
    }
}
