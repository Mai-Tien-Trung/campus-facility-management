package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserBlacklistRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.UserBlacklistServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for the admin "warn blacklisted user" service entry point.
 */
@ExtendWith(MockitoExtension.class)
class UserBlacklistServiceWarningEmailTest {

    @Mock private UserBlacklistRepository blacklistRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;

    private UserBlacklistServiceImpl service;

    private static final UUID USER_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new UserBlacklistServiceImpl(blacklistRepository, userRepository, emailService);
        ReflectionTestUtils.setField(service, "blacklistThresholdCredits", 50);
    }

    @Test
    void sendWarningEmail_sendsBorrowEmailWithTemplateAndMessage() {
        User user = User.builder()
                .email("victim@x.com")
                .fullName("V")
                .passwordHash("h")
                .role("STUDENT")
                .credibilityTokens(30)
                .build();
        ReflectionTestUtils.setField(user, "id", USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        String sentTo = service.sendWarningEmail(USER_ID, "Please review your recent violations.");

        assertEquals("victim@x.com", sentTo);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> modelCaptor = ArgumentCaptor.forClass(Map.class);
        verify(emailService, times(1))
                .sendBorrowEmail(eq(BorrowEmailType.BLACKLIST_WARNING), eq("victim@x.com"), modelCaptor.capture());

        Map<String, Object> model = modelCaptor.getValue();
        assertNotNull(model);
        assertEquals("Please review your recent violations.", model.get("customMessage"));
        assertEquals(30, model.get("currentCredits"));
    }

    @Test
    void sendWarningEmail_blankMessage_rejected() {
        assertThrows(BadRequestException.class, () -> service.sendWarningEmail(USER_ID, "  "));
        verify(emailService, never()).sendBorrowEmail(any(), any(), any());
    }

    @Test
    void sendWarningEmail_nullMessage_rejected() {
        assertThrows(BadRequestException.class, () -> service.sendWarningEmail(USER_ID, null));
        verify(emailService, never()).sendBorrowEmail(any(), any(), any());
    }

    @Test
    void sendWarningEmail_unknownUser_throwsNotFound() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.sendWarningEmail(USER_ID, "msg"));
    }
}
