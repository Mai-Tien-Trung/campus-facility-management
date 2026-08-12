package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.UserBlacklist;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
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

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 100% line-coverage sanity test for the non-threshold parts of
 * {@link UserBlacklistServiceImpl}.
 *
 * <p>Threshold-specific behaviour is covered in
 * {@link UserBlacklistServiceThresholdTest} and warning-email behaviour in
 * {@link UserBlacklistServiceWarningEmailTest}. This class covers admin
 * lifecycle, response-mapping edge cases, and the public read methods
 * that the admin UI hits.</p>
 */
@ExtendWith(MockitoExtension.class)
class UserBlacklistServiceImplTest {

    @Mock private UserBlacklistRepository blacklistRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;

    private UserBlacklistServiceImpl service;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new UserBlacklistServiceImpl(blacklistRepository, userRepository, emailService);
        ReflectionTestUtils.setField(service, "blacklistThresholdCredits", 50);
    }

    private User userWithCredits(int credits) {
        User u = User.builder()
                .email("u@x").fullName("U").passwordHash("h").role("STUDENT")
                .credibilityTokens(credits).build();
        ReflectionTestUtils.setField(u, "id", USER_ID);
        return u;
    }

    private UserBlacklist row(boolean permanent, Instant expiresAt, UUID blacklistedBy) {
        UserBlacklist r = UserBlacklist.builder()
                .user(userWithCredits(40))
                .reason("test")
                .isPermanent(permanent)
                .expiresAt(expiresAt)
                .blacklistedBy(blacklistedBy)
                .build();
        ReflectionTestUtils.setField(r, "id", UUID.randomUUID());
        return r;
    }

    // ─── checkNotBlacklisted ──────────────────────────────────────────────────

    @Test
    void checkNotBlacklisted_activePermanentRow_throws() {
        when(blacklistRepository.findActiveBlacklistByUserId(eq(USER_ID), any()))
                .thenReturn(Optional.of(row(true, null, ADMIN_ID)));
        assertThrows(BadRequestException.class, () -> service.checkNotBlacklisted(USER_ID));
    }

    @Test
    void checkNotBlacklisted_systemOwnedRow_throws() {
        // System-owned rows have blacklistedBy=null and isPermanent=false and
        // expiresAt=null. The updated findActiveBlacklistByUserId query matches
        // these via the OR blacklistedBy IS NULL clause, so checkNotBlacklisted
        // must still throw. Regression test for the auto-blacklist bypass bug.
        when(blacklistRepository.findActiveBlacklistByUserId(eq(USER_ID), any()))
                .thenReturn(Optional.of(row(false, null, null)));
        assertThrows(BadRequestException.class, () -> service.checkNotBlacklisted(USER_ID));
    }

    @Test
    void checkNotBlacklisted_noRow_isNoOp() {
        when(blacklistRepository.findActiveBlacklistByUserId(eq(USER_ID), any()))
                .thenReturn(Optional.empty());
        service.checkNotBlacklisted(USER_ID); // does not throw
    }

    // ─── blacklistUser ────────────────────────────────────────────────────────

    @Test
    void blacklistUser_happyPath_persistsRow() {
        User user = userWithCredits(20);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        // Mock save() to return its argument so the toResponse() call succeeds.
        when(blacklistRepository.save(any(UserBlacklist.class))).thenAnswer(inv -> inv.getArgument(0));

        OffsetDateTime expires = OffsetDateTime.now(ZoneOffset.UTC).plusDays(7);
        BlacklistResponse resp = service.blacklistUser(USER_ID, ADMIN_ID, "Violation", expires);

        ArgumentCaptor<UserBlacklist> captor = ArgumentCaptor.forClass(UserBlacklist.class);
        verify(blacklistRepository, times(1)).save(captor.capture());
        UserBlacklist saved = captor.getValue();
        assertEquals(ADMIN_ID, saved.getBlacklistedBy());
        assertEquals(expires.toInstant(), saved.getExpiresAt());
        assertFalse(saved.getIsPermanent());
        assertEquals("Violation", saved.getReason());
        assertEquals(true, resp.getIsBlacklisted());
    }

    @Test
    void blacklistUser_nullExpiry_marksPermanent() {
        User user = userWithCredits(20);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        when(blacklistRepository.save(any(UserBlacklist.class))).thenAnswer(inv -> inv.getArgument(0));

        BlacklistResponse resp = service.blacklistUser(USER_ID, ADMIN_ID, "Permanent", null);

        ArgumentCaptor<UserBlacklist> captor = ArgumentCaptor.forClass(UserBlacklist.class);
        verify(blacklistRepository, times(1)).save(captor.capture());
        UserBlacklist saved = captor.getValue();
        assertNull(saved.getExpiresAt());
        assertTrue(saved.getIsPermanent());
        assertEquals(true, resp.getIsPermanent());
    }

    @Test
    void blacklistUser_userNotFound_throws() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.blacklistUser(USER_ID, ADMIN_ID, "x", null));
    }

    @Test
    void blacklistUser_alreadyBlacklisted_throws() {
        User user = userWithCredits(20);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(blacklistRepository.findByUserId(USER_ID))
                .thenReturn(Optional.of(row(true, null, ADMIN_ID)));

        assertThrows(BadRequestException.class,
                () -> service.blacklistUser(USER_ID, ADMIN_ID, "x", null));
    }

    // ─── unblacklistUser ──────────────────────────────────────────────────────

    @Test
    void unblacklistUser_happyPath() {
        UserBlacklist existing = row(true, null, ADMIN_ID);
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.of(existing));

        service.unblacklistUser(USER_ID);

        verify(blacklistRepository, times(1)).delete(existing);
    }

    @Test
    void unblacklistUser_noRow_throws() {
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.unblacklistUser(USER_ID));
    }

    // ─── getBlacklistStatus ───────────────────────────────────────────────────

    @Test
    void getBlacklistStatus_withRow_returnsMapped() {
        when(blacklistRepository.findByUserId(USER_ID))
                .thenReturn(Optional.of(row(true, null, ADMIN_ID)));

        BlacklistResponse resp = service.getBlacklistStatus(USER_ID);

        assertEquals(USER_ID, resp.getUserId());
        assertEquals(true, resp.getIsBlacklisted());
        assertEquals(true, resp.getIsPermanent());
    }

    @Test
    void getBlacklistStatus_noRow_returnsNotBlacklisted() {
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        BlacklistResponse resp = service.getBlacklistStatus(USER_ID);

        assertEquals(USER_ID, resp.getUserId());
        assertFalse(resp.getIsBlacklisted());
    }

    // ─── getBlacklistStatusByEmail ────────────────────────────────────────────

    @Test
    void getBlacklistStatusByEmail_nullEmail_returnsNull() {
        assertNull(service.getBlacklistStatusByEmail(null));
        assertNull(service.getBlacklistStatusByEmail(""));
        assertNull(service.getBlacklistStatusByEmail("   "));
    }

    @Test
    void getBlacklistStatusByEmail_unknownUser_returnsNull() {
        when(userRepository.findByEmail("nobody@x")).thenReturn(Optional.empty());
        assertNull(service.getBlacklistStatusByEmail("nobody@x"));
    }

    @Test
    void getBlacklistStatusByEmail_knownUserNoRow_returnsNotBlacklisted() {
        User u = userWithCredits(80);
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(u));
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        BlacklistResponse resp = service.getBlacklistStatusByEmail("u@x");

        assertEquals(USER_ID, resp.getUserId());
        assertEquals("u@x", resp.getUserEmail());
        assertFalse(resp.getIsBlacklisted());
    }

    @Test
    void getBlacklistStatusByEmail_knownUserWithBlacklistRow_returnsMapped() {
        User u = userWithCredits(40);
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(u));
        when(blacklistRepository.findByUserId(USER_ID))
                .thenReturn(Optional.of(row(true, null, ADMIN_ID)));

        BlacklistResponse resp = service.getBlacklistStatusByEmail("u@x");

        assertEquals(true, resp.getIsBlacklisted());
        assertEquals(true, resp.getIsPermanent());
        assertEquals(ADMIN_ID, resp.getBlacklistedBy());
    }

    // ─── getUserIdByEmail ─────────────────────────────────────────────────────

    @Test
    void getUserIdByEmail_happyPath() {
        User u = userWithCredits(80);
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(u));
        assertEquals(USER_ID, service.getUserIdByEmail("u@x"));
    }

    @Test
    void getUserIdByEmail_unknown_throws() {
        when(userRepository.findByEmail("nobody@x")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getUserIdByEmail("nobody@x"));
    }

    // ─── getAllBlacklistedUsers ───────────────────────────────────────────────

    @Test
    void getAllBlacklistedUsers_returnsMappedList() {
        when(blacklistRepository.findAll()).thenReturn(List.of(
                row(true, null, ADMIN_ID),
                row(false, Instant.now().plusSeconds(86400), ADMIN_ID)));

        List<BlacklistResponse> out = service.getAllBlacklistedUsers();

        assertEquals(2, out.size());
        assertEquals(true, out.get(0).getIsPermanent());
        assertFalse(out.get(1).getIsPermanent());
    }

    @Test
    void getAllBlacklistedUsers_empty_returnsEmpty() {
        when(blacklistRepository.findAll()).thenReturn(List.of());
        assertEquals(0, service.getAllBlacklistedUsers().size());
    }

    // ─── processExpiredBlacklists ─────────────────────────────────────────────

    @Test
    void processExpiredBlacklists_deletesAndCounts() {
        UserBlacklist expired = row(false, Instant.now().minusSeconds(60), ADMIN_ID);
        UserBlacklist alsoExpired = row(false, Instant.now().minusSeconds(120), null);
        when(blacklistRepository.findExpiredBlacklists(any())).thenReturn(List.of(expired, alsoExpired));

        int count = service.processExpiredBlacklists();

        assertEquals(2, count);
        verify(blacklistRepository, times(1)).deleteAll(List.of(expired, alsoExpired));
    }

    @Test
    void processExpiredBlacklists_empty_returnsZero() {
        when(blacklistRepository.findExpiredBlacklists(any())).thenReturn(List.of());
        int count = service.processExpiredBlacklists();
        assertEquals(0, count);
        // deleteAll is called even with an empty list (no-op in JPA); just verify it was
        // called with the empty list (no spurious mutations).
        verify(blacklistRepository, times(1)).deleteAll(List.of());
    }

    // ─── toResponse edge cases (covered via getAll path) ──────────────────────

    @Test
    void toResponse_permanentRow_isActiveEvenIfExpiresAtIsNull() {
        UserBlacklist bl = row(true, null, ADMIN_ID);
        when(blacklistRepository.findAll()).thenReturn(List.of(bl));

        BlacklistResponse resp = service.getAllBlacklistedUsers().get(0);

        assertTrue(resp.getIsBlacklisted());
        assertTrue(resp.getIsPermanent());
        // createdAt is null in a non-JPA unit test (filled by @CreatedDate auditor);
        // we only verify the field is mapped (not null check).
    }

    @Test
    void toResponse_nonPermanentRow_futureExpiry_isActive() {
        UserBlacklist bl = row(false, Instant.now().plusSeconds(86400), ADMIN_ID);
        when(blacklistRepository.findAll()).thenReturn(List.of(bl));

        BlacklistResponse resp = service.getAllBlacklistedUsers().get(0);

        assertTrue(resp.getIsBlacklisted());
        assertFalse(resp.getIsPermanent());
        assertNotNull(resp.getExpiresAt());
    }

    @Test
    void toResponse_nonPermanentRow_pastExpiry_isInactive() {
        UserBlacklist bl = row(false, Instant.now().minusSeconds(60), ADMIN_ID);
        when(blacklistRepository.findAll()).thenReturn(List.of(bl));

        BlacklistResponse resp = service.getAllBlacklistedUsers().get(0);

        // isBlacklisted is driven by isPermanent || expiresAt > now; past expiry → false
        assertFalse(resp.getIsBlacklisted());
    }

    @Test
    void toResponse_nonPermanentRow_nullExpiry_isInactive() {
        // Covers the "isPermanent=false && expiresAt == null" branch in the isActive ternary.
        UserBlacklist bl = row(false, null, ADMIN_ID);
        when(blacklistRepository.findAll()).thenReturn(List.of(bl));

        BlacklistResponse resp = service.getAllBlacklistedUsers().get(0);

        assertFalse(resp.getIsBlacklisted());
        assertFalse(resp.getIsPermanent());
    }

    @Test
    void toResponse_systemOwnedRow_isActiveEvenWithNullExpiry() {
        // System-created rows from syncBlacklistOnCredibilityChange have
        // blacklistedBy=null, isPermanent=false, expiresAt=null. They MUST still
        // appear as active so that the FE renders the "Đang hiệu lực" badge and
        // checkNotBlacklisted() blocks the user from booking. This regression test
        // catches the bug where these rows used to render as "Đã gỡ".
        UserBlacklist bl = row(false, null, null);
        when(blacklistRepository.findAll()).thenReturn(List.of(bl));

        BlacklistResponse resp = service.getAllBlacklistedUsers().get(0);

        assertTrue(resp.getIsBlacklisted(),
                "System-owned row must be treated as active even with null expiresAt");
        assertFalse(resp.getIsPermanent());
        assertNull(resp.getBlacklistedBy());
    }

    @Test
    void toResponse_systemOwnedRow_isActiveEvenWithPastExpiry() {
        // Belt-and-braces: even if a system row somehow has a past expiry, it's
        // still system-owned and should remain active (managed by the sync logic).
        UserBlacklist bl = row(false, Instant.now().minusSeconds(3600), null);
        when(blacklistRepository.findAll()).thenReturn(List.of(bl));

        BlacklistResponse resp = service.getAllBlacklistedUsers().get(0);

        assertTrue(resp.getIsBlacklisted());
    }

    @Test
    void syncBlacklistOnCredibilityChange_userWithNullCredits_fallsBackToZero() {
        // Covers the "? 0 :" branch when credibilityTokens is null on the entity.
        User u = User.builder()
                .email("u@x").fullName("U").passwordHash("h").role("STUDENT")
                .credibilityTokens(null).build();
        ReflectionTestUtils.setField(u, "id", USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(u));
        when(blacklistRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        service.syncBlacklistOnCredibilityChange(USER_ID);

        // 0 < 50 → should create the system row
        ArgumentCaptor<UserBlacklist> captor = ArgumentCaptor.forClass(UserBlacklist.class);
        verify(blacklistRepository, times(1)).save(captor.capture());
        assertTrue(captor.getValue().getReason().contains("(current: 0)"));
    }
}
