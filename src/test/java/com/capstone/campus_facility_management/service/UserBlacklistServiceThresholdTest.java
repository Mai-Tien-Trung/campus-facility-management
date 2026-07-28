package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.UserBlacklist;
import com.capstone.campus_facility_management.repository.UserBlacklistRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.impl.UserBlacklistServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the credibility-driven blacklist auto-sync introduced on 2026-07-29.
 *
 * <p>Verifies the policy:
 * <ul>
 *   <li>User with credits &lt; threshold (default 50) and no existing row → new system-owned row created.</li>
 *   <li>User with credits &gt;= threshold and a system-owned row → row removed.</li>
 *   <li>User with credits &gt;= threshold but admin-owned row → row left untouched.</li>
 *   <li>User with credits &lt; threshold but already blacklisted by admin → row left untouched (no overwrite).</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class UserBlacklistServiceThresholdTest {

    @Mock private UserBlacklistRepository blacklistRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;

    private UserBlacklistServiceImpl service;

    private static final int THRESHOLD = 50;
    private static final UUID USER_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new UserBlacklistServiceImpl(blacklistRepository, userRepository, emailService);
        ReflectionTestUtils.setField(service, "blacklistThresholdCredits", THRESHOLD);
    }

    private User userWithCredits(int credits) {
        User u = User.builder()
                .email("u@x")
                .fullName("U")
                .passwordHash("h")
                .role("STUDENT")
                .credibilityTokens(credits)
                .build();
        // id lives on BaseEntity and is not picked up by the child @Builder.
        ReflectionTestUtils.setField(u, "id", USER_ID);
        return u;
    }

    @Test
    void userBelowThreshold_createsSystemOwnedBlacklistRow() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(userWithCredits(40)));
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        service.syncBlacklistOnCredibilityChange(USER_ID);

        ArgumentCaptor<UserBlacklist> captor = ArgumentCaptor.forClass(UserBlacklist.class);
        verify(blacklistRepository, times(1)).save(captor.capture());
        UserBlacklist saved = captor.getValue();
        assertNotNull(saved);
        assertNull(saved.getBlacklistedBy(), "system-created row must have null blacklistedBy");
        assertEquals(false, saved.getIsPermanent(), "system-created row must be soft (isPermanent=false)");
        assertTrue(saved.getReason().contains("below " + THRESHOLD),
                "reason should mention threshold; was: " + saved.getReason());
    }

    @Test
    void userAboveThreshold_removesSystemOwnedRow() {
        User u = userWithCredits(60);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(u));
        UserBlacklist existing = UserBlacklist.builder()
                .user(u)
                .reason("auto")
                .blacklistedBy(null)        // system-owned
                .isPermanent(false)
                .build();
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.of(existing));

        service.syncBlacklistOnCredibilityChange(USER_ID);

        verify(blacklistRepository, times(1)).delete(existing);
        verify(blacklistRepository, never()).save(any());
    }

    @Test
    void userAboveThreshold_doesNotTouchAdminOwnedRow() {
        User u = userWithCredits(60);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(u));
        UUID adminId = UUID.randomUUID();
        UserBlacklist existing = UserBlacklist.builder()
                .user(u)
                .reason("admin")
                .blacklistedBy(adminId)      // admin-owned
                .isPermanent(false)
                .build();
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.of(existing));

        service.syncBlacklistOnCredibilityChange(USER_ID);

        verify(blacklistRepository, never()).delete(any());
        verify(blacklistRepository, never()).save(any());
    }

    @Test
    void userBelowThreshold_butAlreadyBlacklisted_doesNotDuplicate() {
        User u = userWithCredits(40);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(u));
        UUID adminId = UUID.randomUUID();
        UserBlacklist existing = UserBlacklist.builder()
                .user(u)
                .reason("admin")
                .blacklistedBy(adminId)      // admin-owned
                .isPermanent(false)
                .build();
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.of(existing));

        service.syncBlacklistOnCredibilityChange(USER_ID);

        verify(blacklistRepository, never()).save(any());
        verify(blacklistRepository, never()).delete(any());
    }

    @Test
    void userNotFound_isANoOp() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        service.syncBlacklistOnCredibilityChange(USER_ID);

        verify(blacklistRepository, never()).save(any());
        verify(blacklistRepository, never()).delete(any());
    }

    @Test
    void userWithExactlyThreshold_isNotBlacklisted() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(userWithCredits(50)));
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        service.syncBlacklistOnCredibilityChange(USER_ID);

        verify(blacklistRepository, never()).save(any());
    }
}
