package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.EquipmentBorrowPenalty;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentBorrowPenaltyRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.EquipmentBorrowPenaltyServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 100% line-coverage sanity test for {@link EquipmentBorrowPenaltyServiceImpl}.
 *
 * <p>Covers the apply-penalty path (happy + parameter-validation), the
 * NOT_COLLECTED / OVERDUE convenience methods (including idempotency),
 * the eligibility check, and the auto-blacklist hook fired from each
 * apply path (policy 2026-07-29).</p>
 */
@ExtendWith(MockitoExtension.class)
class EquipmentBorrowPenaltyServiceImplTest {

    @Mock private EquipmentBorrowPenaltyRepository penaltyRepository;
    @Mock private UserRepository userRepository;
    @Mock private BorrowRequestRepository borrowRequestRepository;
    @Mock private UserBlacklistService blacklistService;

    private EquipmentBorrowPenaltyServiceImpl service;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID BORROW_REQUEST_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new EquipmentBorrowPenaltyServiceImpl(
                penaltyRepository, userRepository, borrowRequestRepository, blacklistService);
        ReflectionTestUtils.setField(service, "maxPenaltyTokensToBlock", 30);
        ReflectionTestUtils.setField(service, "penaltyTokens", 10);
        ReflectionTestUtils.setField(service, "penaltyValidityDays", 30);
    }

    private User userWithCredits(int credits) {
        User u = User.builder()
                .email("u@x").fullName("U").passwordHash("h").role("STUDENT")
                .credibilityTokens(credits).build();
        ReflectionTestUtils.setField(u, "id", USER_ID);
        return u;
    }

    private BorrowRequest borrowRequest() {
        BorrowRequest br = new BorrowRequest();
        br.setId(BORROW_REQUEST_ID);
        br.setEventPurpose("Class workshop");
        ReflectionTestUtils.setField(br, "id", BORROW_REQUEST_ID);
        return br;
    }

    // ─── checkBorrowEligibility ───────────────────────────────────────────────

    @Test
    void checkBorrowEligibility_underLimit_isOk() {
        when(penaltyRepository.sumActivePenaltyTokens(USER_ID)).thenReturn(10);
        service.checkBorrowEligibility(USER_ID);
    }

    @Test
    void checkBorrowEligibility_nullSum_isOk() {
        when(penaltyRepository.sumActivePenaltyTokens(USER_ID)).thenReturn(null);
        service.checkBorrowEligibility(USER_ID);
    }

    @Test
    void checkBorrowEligibility_atLimit_throws() {
        when(penaltyRepository.sumActivePenaltyTokens(USER_ID)).thenReturn(30);
        assertThrows(BadRequestException.class, () -> service.checkBorrowEligibility(USER_ID));
    }

    @Test
    void checkBorrowEligibility_aboveLimit_throws() {
        when(penaltyRepository.sumActivePenaltyTokens(USER_ID)).thenReturn(99);
        assertThrows(BadRequestException.class, () -> service.checkBorrowEligibility(USER_ID));
    }

    // ─── applyPenalty ─────────────────────────────────────────────────────────

    @Test
    void applyPenalty_happyPath_deductsAndClampsToZeroAndTriggersBlacklistSync() {
        User user = userWithCredits(5); // would go negative, but clamped to 0
        BorrowRequest br = borrowRequest();
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.DAYS);

        service.applyPenalty(user, br, 10, "NOT_COLLECTED", expiresAt);

        ArgumentCaptor<EquipmentBorrowPenalty> captor = ArgumentCaptor.forClass(EquipmentBorrowPenalty.class);
        verify(penaltyRepository, times(1)).save(captor.capture());
        EquipmentBorrowPenalty saved = captor.getValue();
        assertEquals(10, saved.getTokensDeducted());
        assertEquals("NOT_COLLECTED", saved.getReason());
        assertEquals(expiresAt, saved.getExpiresAt());
        assertEquals(false, saved.getIsRestored());

        verify(userRepository, times(1)).save(user);
        assertEquals(0, user.getCredibilityTokens()); // clamped to 0
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void applyPenalty_zeroTokens_throws() {
        User user = userWithCredits(50);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, borrowRequest(), 0, "x", Instant.now().plusSeconds(60)));
        verify(penaltyRepository, never()).save(any());
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void applyPenalty_negativeTokens_throws() {
        User user = userWithCredits(50);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, borrowRequest(), -1, "x", Instant.now().plusSeconds(60)));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void applyPenalty_nullExpiry_throws() {
        User user = userWithCredits(50);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, borrowRequest(), 5, "x", null));
    }

    @Test
    void applyPenalty_pastExpiry_throws() {
        User user = userWithCredits(50);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, borrowRequest(), 5, "x", Instant.now().minusSeconds(60)));
    }

    // ─── applyNotCollectedPenalty ─────────────────────────────────────────────

    @Test
    void applyNotCollectedPenalty_happyPath_usesDefaultTokensAnd30Days() {
        User user = userWithCredits(100);
        BorrowRequest br = borrowRequest();
        when(penaltyRepository.existsActiveByBorrowRequestIdAndReasonPrefix(
                BORROW_REQUEST_ID, "NOT_COLLECTED:")).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(borrowRequestRepository.findById(BORROW_REQUEST_ID)).thenReturn(Optional.of(br));

        service.applyNotCollectedPenalty(USER_ID, BORROW_REQUEST_ID);

        ArgumentCaptor<EquipmentBorrowPenalty> captor = ArgumentCaptor.forClass(EquipmentBorrowPenalty.class);
        verify(penaltyRepository, times(1)).save(captor.capture());
        EquipmentBorrowPenalty saved = captor.getValue();
        assertEquals(10, saved.getTokensDeducted());
        assertEquals(90, user.getCredibilityTokens());
        assertTrue(saved.getReason().contains("NOT_COLLECTED"));
        assertTrue(saved.getReason().contains("Class workshop"));
        assertTrue(saved.getExpiresAt().isAfter(Instant.now()));
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void applyNotCollectedPenalty_alreadyApplied_isIdempotent() {
        when(penaltyRepository.existsActiveByBorrowRequestIdAndReasonPrefix(
                BORROW_REQUEST_ID, "NOT_COLLECTED:")).thenReturn(true);

        service.applyNotCollectedPenalty(USER_ID, BORROW_REQUEST_ID);

        verify(penaltyRepository, never()).save(any());
        verify(userRepository, never()).findById(any());
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void applyNotCollectedPenalty_userNotFound_throws() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.applyNotCollectedPenalty(USER_ID, BORROW_REQUEST_ID));
    }

    @Test
    void applyNotCollectedPenalty_borrowRequestNotFound_throws() {
        User user = userWithCredits(100);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(borrowRequestRepository.findById(BORROW_REQUEST_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.applyNotCollectedPenalty(USER_ID, BORROW_REQUEST_ID));
    }

    // ─── applyOverduePenalty ──────────────────────────────────────────────────

    @Test
    void applyOverduePenalty_happyPath_usesDefaultTokensAnd30Days() {
        User user = userWithCredits(100);
        BorrowRequest br = borrowRequest();
        when(penaltyRepository.existsActiveByBorrowRequestIdAndReasonPrefix(
                BORROW_REQUEST_ID, "OVERDUE:")).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(borrowRequestRepository.findById(BORROW_REQUEST_ID)).thenReturn(Optional.of(br));

        service.applyOverduePenalty(USER_ID, BORROW_REQUEST_ID);

        ArgumentCaptor<EquipmentBorrowPenalty> captor = ArgumentCaptor.forClass(EquipmentBorrowPenalty.class);
        verify(penaltyRepository, times(1)).save(captor.capture());
        EquipmentBorrowPenalty saved = captor.getValue();
        assertEquals(10, saved.getTokensDeducted());
        assertEquals(90, user.getCredibilityTokens());
        assertTrue(saved.getReason().contains("OVERDUE"));
        assertTrue(saved.getReason().contains("Class workshop"));
        assertTrue(saved.getExpiresAt().isAfter(Instant.now()));
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void applyOverduePenalty_alreadyApplied_isIdempotent() {
        when(penaltyRepository.existsActiveByBorrowRequestIdAndReasonPrefix(
                eq(BORROW_REQUEST_ID), eq("OVERDUE:"))).thenReturn(true);

        service.applyOverduePenalty(USER_ID, BORROW_REQUEST_ID);

        verify(penaltyRepository, never()).save(any());
        verify(userRepository, never()).findById(any());
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void applyOverduePenalty_userNotFound_throws() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.applyOverduePenalty(USER_ID, BORROW_REQUEST_ID));
    }

    @Test
    void applyOverduePenalty_borrowRequestNotFound_throws() {
        User user = userWithCredits(100);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(borrowRequestRepository.findById(BORROW_REQUEST_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.applyOverduePenalty(USER_ID, BORROW_REQUEST_ID));
    }

    // ─── getEffectiveCredibilityTokens ────────────────────────────────────────

    @Test
    void getEffectiveCredibilityTokens_happyPath() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(userWithCredits(42)));
        assertEquals(42, service.getEffectiveCredibilityTokens(USER_ID));
    }

    @Test
    void getEffectiveCredibilityTokens_userNotFound_throws() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.getEffectiveCredibilityTokens(USER_ID));
    }

    // ─── getActivePenaltyTokens ───────────────────────────────────────────────

    @Test
    void getActivePenaltyTokens_nullSum_returnsZero() {
        when(penaltyRepository.sumActivePenaltyTokens(USER_ID)).thenReturn(null);
        assertEquals(0, service.getActivePenaltyTokens(USER_ID));
    }

    @Test
    void getActivePenaltyTokens_returnsSum() {
        when(penaltyRepository.sumActivePenaltyTokens(USER_ID)).thenReturn(15);
        assertEquals(15, service.getActivePenaltyTokens(USER_ID));
    }
}
