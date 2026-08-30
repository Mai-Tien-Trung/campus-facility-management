package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateUserRequest;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.AdminUserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceImplSuperAdminTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CloudinaryService cloudinaryService;
    @Mock private EmailService emailService;

    @InjectMocks
    private AdminUserServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "frontendUrl", "http://localhost:3000");
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });
    }

    @Test
    void createsSuperAdminWhenExplicitlyRequested() {
        CreateUserRequest request = new CreateUserRequest();
        request.setEmail("NEW.ADMIN@FPT.EDU.VN");
        request.setRole("ADMIN");
        request.setIsSuperAdmin(true);

        UserResponse response = service.createUser(request);

        assertEquals("admin", response.getRole());
        assertTrue(response.isSuperAdmin());
        assertEquals("new.admin@fpt.edu.vn", response.getEmail());
    }

    @Test
    void defaultsNewAccountToRegularUser() {
        CreateUserRequest request = new CreateUserRequest();
        request.setEmail("user@fpt.edu.vn");

        UserResponse response = service.createUser(request);

        assertEquals("user", response.getRole());
        assertFalse(response.isSuperAdmin());
    }

    @Test
    void neverAppliesSuperAdminFlagToUserRole() {
        CreateUserRequest request = new CreateUserRequest();
        request.setEmail("user@fpt.edu.vn");
        request.setRole("USER");
        request.setIsSuperAdmin(true);

        UserResponse response = service.createUser(request);

        assertEquals("user", response.getRole());
        assertFalse(response.isSuperAdmin());
    }
}
