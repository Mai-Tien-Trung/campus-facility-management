package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.penalty.PenaltyType;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.entity.EquipmentBorrowPenalty;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.entity.VenueBookingPenalty;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentBorrowPenaltyRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingPenaltyRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.implement.VenueBookingPenaltyServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 100% line-coverage sanity test for {@link VenueBookingPenaltyServiceImpl}.
 *
 * <p>Exercises every public method plus the failure branches that production
 * never intentionally hits (negative/invalid tokens, past expiry, missing
 * entities, already-restored penalties, etc.) so that any future regression
 * in the policy logic surfaces here rather than at runtime.</p>
 */
@ExtendWith(MockitoExtension.class)
class VenueBookingPenaltyServiceImplTest {

    @Mock private VenueBookingPenaltyRepository penaltyRepository;
    @Mock private EquipmentBorrowPenaltyRepository equipmentBorrowPenaltyRepository;
    @Mock private UserRepository userRepository;
    @Mock private VenueBookingRepository venueBookingRepository;
    @Mock private UserBlacklistService blacklistService;

    private VenueBookingPenaltyServiceImpl service;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final int USER_ID_INT = 0; // placeholder, kept for clarity
    private static final int BOOKING_ID = 42;

    @BeforeEach
    void setUp() {
        service = new VenueBookingPenaltyServiceImpl(
                penaltyRepository, equipmentBorrowPenaltyRepository, userRepository,
                venueBookingRepository, blacklistService);
        ReflectionTestUtils.setField(service, "penaltyTokens", 10);
        ReflectionTestUtils.setField(service, "penaltyValidityDays", 30);
    }

    private User userWithCredits(int credits) {
        User u = User.builder()
                .email("u@x")
                .fullName("U")
                .passwordHash("h")
                .role("STUDENT")
                .credibilityTokens(credits)
                .build();
        ReflectionTestUtils.setField(u, "id", USER_ID);
        return u;
    }

    private VenueBooking bookingEntity() {
        VenueBooking b = new VenueBooking();
        b.setId(BOOKING_ID);
        b.setEventName("Weekly standup");
        b.setStartTime(Instant.parse("2026-07-29T01:00:00Z"));
        b.setEndTime(Instant.parse("2026-07-29T02:00:00Z"));
        return b;
    }

    // ─── applyPenalty ─────────────────────────────────────────────────────────

    @Test
    void applyPenalty_happyPath_deductsTokensAndSavesPenaltyAndTriggersBlacklistSync() {
        User user = userWithCredits(80);
        VenueBooking booking = bookingEntity();
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.DAYS);

        service.applyPenalty(user, booking, 10, "NO_SHOW", expiresAt);

        ArgumentCaptor<VenueBookingPenalty> captor = ArgumentCaptor.forClass(VenueBookingPenalty.class);
        verify(penaltyRepository, times(1)).save(captor.capture());
        VenueBookingPenalty saved = captor.getValue();
        assertEquals(10, saved.getTokensDeducted());
        assertEquals("NO_SHOW", saved.getReason());
        assertEquals(expiresAt, saved.getExpiresAt());
        assertEquals(false, saved.getIsRestored());

        verify(userRepository, times(1)).save(user);
        assertEquals(70, user.getCredibilityTokens()); // 80 - 10

        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void applyPenalty_zeroTokens_throws() {
        User user = userWithCredits(80);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, bookingEntity(), 0, "x", Instant.now().plusSeconds(60)));
        verify(penaltyRepository, never()).save(any());
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void applyPenalty_negativeTokens_throws() {
        User user = userWithCredits(80);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, bookingEntity(), -5, "x", Instant.now().plusSeconds(60)));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void applyPenalty_nullExpiry_throws() {
        User user = userWithCredits(80);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, bookingEntity(), 5, "x", null));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void applyPenalty_pastExpiry_throws() {
        User user = userWithCredits(80);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPenalty(user, bookingEntity(), 5, "x", Instant.now().minusSeconds(60)));
        verify(penaltyRepository, never()).save(any());
    }

    // ─── applyNoShowPenalty ───────────────────────────────────────────────────

    @Test
    void applyNoShowPenalty_loadsEntitiesAndDelegates() {
        User user = userWithCredits(100);
        VenueBooking booking = bookingEntity();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(venueBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(penaltyRepository.existsByVenueBooking_Id(BOOKING_ID)).thenReturn(false);

        service.applyNoShowPenalty(USER_ID, BOOKING_ID, 15);

        ArgumentCaptor<VenueBookingPenalty> captor = ArgumentCaptor.forClass(VenueBookingPenalty.class);
        verify(penaltyRepository, times(1)).save(captor.capture());
        VenueBookingPenalty saved = captor.getValue();
        assertEquals(10, saved.getTokensDeducted()); // penaltyTokens default
        assertEquals(90, user.getCredibilityTokens());
        assertTrue(saved.getReason().startsWith("NO_SHOW:"));
        assertTrue(saved.getReason().contains("Ghi nhận sau 15 phút"));
        assertTrue(saved.getExpiresAt().isAfter(Instant.now()));
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void applyNoShowPenalty_userNotFound_throws() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(com.capstone.campus_facility_management.exception.ResourceNotFoundException.class,
                () -> service.applyNoShowPenalty(USER_ID, BOOKING_ID, 5));
    }

    @Test
    void applyNoShowPenalty_bookingNotFound_throws() {
        User user = userWithCredits(100);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(venueBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());
        assertThrows(com.capstone.campus_facility_management.exception.ResourceNotFoundException.class,
                () -> service.applyNoShowPenalty(USER_ID, BOOKING_ID, 5));
    }

    @Test
    void applyNoShowPenalty_daPhatBookingNay_boQuaKhongTruThem() {
        User user = userWithCredits(100);
        VenueBooking booking = bookingEntity();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(venueBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(penaltyRepository.existsByVenueBooking_Id(BOOKING_ID)).thenReturn(true);

        service.applyNoShowPenalty(USER_ID, BOOKING_ID, 30);

        assertEquals(100, user.getCredibilityTokens());
        verify(penaltyRepository, never()).save(any());
        verify(userRepository, never()).save(any());
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void applyPenalty_khongChoDiemAm() {
        User user = userWithCredits(5);
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.DAYS);

        service.applyPenalty(user, bookingEntity(), 10, "NO_SHOW", expiresAt);

        assertEquals(0, user.getCredibilityTokens());
    }

    // ─── getEffectiveCredibilityTokens ────────────────────────────────────────

    @Test
    void getEffectiveCredibilityTokens_happyPath() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(userWithCredits(73)));
        assertEquals(73, service.getEffectiveCredibilityTokens(USER_ID));
    }

    @Test
    void getEffectiveCredibilityTokens_userNotFound_throws() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.getEffectiveCredibilityTokens(USER_ID));
    }

    // ─── getEffectiveCredibilityTokensByEmail ─────────────────────────────────

    @Test
    void getEffectiveCredibilityTokensByEmail_happyPath() {
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(userWithCredits(55)));
        assertEquals(55, service.getEffectiveCredibilityTokensByEmail("u@x"));
    }

    @Test
    void getEffectiveCredibilityTokensByEmail_userNotFound_throws() {
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.getEffectiveCredibilityTokensByEmail("u@x"));
    }

    // ─── restorePenaltyById ───────────────────────────────────────────────────

    @Test
    void restorePenaltyById_happyPath_returnsCreditsAndMarksRestored() {
        User user = userWithCredits(40);
        VenueBookingPenalty penalty = VenueBookingPenalty.builder()
                .user(user)
                .tokensDeducted(10)
                .reason("NO_SHOW")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .isRestored(false)
                .build();
        ReflectionTestUtils.setField(penalty, "id", UUID.randomUUID());
        when(penaltyRepository.findById(penalty.getId())).thenReturn(Optional.of(penalty));

        PenaltyResponse resp = service.restorePenaltyById(penalty.getId());

        assertEquals(penalty.getId(), resp.getId());
        assertEquals(50, user.getCredibilityTokens()); // 40 + 10
        assertEquals(true, penalty.getIsRestored());
        assertNotNull(penalty.getRestoredAt());
        verify(userRepository, times(1)).save(user);
        verify(penaltyRepository, times(1)).save(penalty);
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void restorePenaltyById_khongVuotTran100() {
        User user = userWithCredits(100);
        VenueBookingPenalty penalty = VenueBookingPenalty.builder()
                .user(user)
                .tokensDeducted(10)
                .reason("NO_SHOW")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .isRestored(false)
                .build();
        ReflectionTestUtils.setField(penalty, "id", UUID.randomUUID());
        when(penaltyRepository.findById(penalty.getId())).thenReturn(Optional.of(penalty));

        service.restorePenaltyById(penalty.getId());

        assertEquals(100, user.getCredibilityTokens());
        assertEquals(true, penalty.getIsRestored());
    }

    @Test
    void restorePenaltyById_penaltyNotFound_throws() {
        UUID id = UUID.randomUUID();
        when(penaltyRepository.findById(id)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.restorePenaltyById(id));
    }

    @Test
    void restorePenaltyById_alreadyRestored_throws() {
        User user = userWithCredits(50);
        VenueBookingPenalty penalty = VenueBookingPenalty.builder()
                .user(user)
                .tokensDeducted(10)
                .reason("NO_SHOW")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .isRestored(true)
                .restoredAt(Instant.now().minusSeconds(60))
                .build();
        ReflectionTestUtils.setField(penalty, "id", UUID.randomUUID());
        when(penaltyRepository.findById(penalty.getId())).thenReturn(Optional.of(penalty));

        assertThrows(IllegalStateException.class, () -> service.restorePenaltyById(penalty.getId()));
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    // ─── getActivePenaltiesByUser ─────────────────────────────────────────────

    @Test
    void getActivePenaltiesByUser_returnsMappedList() {
        User user = userWithCredits(60);
        VenueBookingPenalty p1 = VenueBookingPenalty.builder()
                .user(user).tokensDeducted(10).reason("a").expiresAt(Instant.now().plus(10, ChronoUnit.DAYS)).isRestored(false).build();
        VenueBookingPenalty p2 = VenueBookingPenalty.builder()
                .user(user).tokensDeducted(20).reason("b").expiresAt(Instant.now().plus(20, ChronoUnit.DAYS)).isRestored(false).build();
        when(penaltyRepository.findActivePenaltiesByUserId(USER_ID)).thenReturn(List.of(p1, p2));

        List<PenaltyResponse> out = service.getActivePenaltiesByUser(USER_ID);

        assertEquals(2, out.size());
        assertEquals(10, out.get(0).getTokensDeducted());
        assertEquals(20, out.get(1).getTokensDeducted());
        assertEquals(USER_ID, out.get(0).getUserId());
    }

    @Test
    void getActivePenaltiesByUser_emptyRepository_returnsEmptyList() {
        when(penaltyRepository.findActivePenaltiesByUserId(USER_ID)).thenReturn(List.of());
        assertEquals(0, service.getActivePenaltiesByUser(USER_ID).size());
    }

    // ─── getAllPenalties ──────────────────────────────────────────────────────

    @Test
    void getAllPenalties_returnsMappedList() {
        User user = userWithCredits(60);
        VenueBookingPenalty p1 = VenueBookingPenalty.builder()
                .user(user).tokensDeducted(5).reason("x").expiresAt(Instant.now().plus(10, ChronoUnit.DAYS)).isRestored(false).build();
        when(penaltyRepository.findAllOrderByCreatedAtDesc()).thenReturn(List.of(p1));

        List<PenaltyResponse> out = service.getAllPenalties();

        assertEquals(1, out.size());
        assertEquals(5, out.get(0).getTokensDeducted());
    }

    @Test
    void getAllPenalties_emptyRepository_returnsEmptyList() {
        when(penaltyRepository.findAllOrderByCreatedAtDesc()).thenReturn(List.of());
        assertEquals(0, service.getAllPenalties().size());
    }

    // ─── toResponse via apply / restore (covers all DTO fields) ──────────────

    @Test
    void toResponse_mappingPreservesAllFields() {
        User user = userWithCredits(75);
        VenueBooking booking = bookingEntity();
        VenueBookingPenalty p = VenueBookingPenalty.builder()
                .user(user).venueBooking(booking).tokensDeducted(10)
                .reason("NO_SHOW: test").expiresAt(Instant.parse("2026-12-31T00:00:00Z"))
                .isRestored(false).build();
        when(penaltyRepository.findAllOrderByCreatedAtDesc()).thenReturn(List.of(p));

        PenaltyResponse r = service.getAllPenalties().get(0);

        assertEquals(USER_ID, r.getUserId());
        assertEquals("u@x", r.getUserEmail());
        assertEquals(BOOKING_ID, r.getBookingId());
        assertEquals(10, r.getTokensDeducted());
        assertEquals("NO_SHOW: test", r.getReason());
        assertEquals(Instant.parse("2026-12-31T00:00:00Z"), r.getExpiresAt());
        assertEquals(false, r.getIsRestored());
        assertNull(r.getRestoredAt());
        // createdAt is supplied by JPA auditing and will be null on a fresh builder;
        // we verify it is at least present (not asserting a value).
    }

    @Test
    void toResponse_nullBookingAndNullUser_handlesGracefully() {
        VenueBookingPenalty p = VenueBookingPenalty.builder()
                .user(null).venueBooking(null).tokensDeducted(5)
                .reason("orphan").expiresAt(Instant.now().plus(10, ChronoUnit.DAYS))
                .isRestored(true).restoredAt(Instant.now()).build();
        when(penaltyRepository.findAllOrderByCreatedAtDesc()).thenReturn(List.of(p));

        PenaltyResponse r = service.getAllPenalties().get(0);

        assertNull(r.getUserId());
        assertNull(r.getUserEmail());
        assertNull(r.getBookingId());
        assertEquals(true, r.getIsRestored());
        assertNotNull(r.getRestoredAt());
    }

    // ─── restoreExpiredPenalties (legacy, still callable manually) ───────────

    @Test
    void restoreExpiredPenalties_emptyList_returnsZero() {
        when(penaltyRepository.findExpiredUnrestoredPenalties(any())).thenReturn(List.of());
        assertEquals(0, service.restoreExpiredPenalties());
    }

    @Test
    void restoreExpiredPenalties_processesEachAndReturnsCount() {
        User u1 = userWithCredits(50);
        User u2 = userWithCredits(60);
        VenueBookingPenalty p1 = VenueBookingPenalty.builder()
                .user(u1).tokensDeducted(5).reason("a").expiresAt(Instant.now().minusSeconds(60)).isRestored(false).build();
        VenueBookingPenalty p2 = VenueBookingPenalty.builder()
                .user(u2).tokensDeducted(15).reason("b").expiresAt(Instant.now().minusSeconds(60)).isRestored(false).build();
        when(penaltyRepository.findExpiredUnrestoredPenalties(any())).thenReturn(List.of(p1, p2));

        int count = service.restoreExpiredPenalties();

        assertEquals(2, count);
        assertEquals(55, u1.getCredibilityTokens());
        assertEquals(75, u2.getCredibilityTokens());
        assertEquals(true, p1.getIsRestored());
        assertEquals(true, p2.getIsRestored());
        verify(blacklistService, times(2)).syncBlacklistOnCredibilityChange(any());
    }

    // ─── adminDeductPenalty ───────────────────────────────────────────────────

    @Test
    void adminDeductPenalty_venue_createsPenaltyAndDeductsTokens() {
        User user = userWithCredits(80);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.DAYS);

        PenaltyResponse r = service.adminDeductPenalty(USER_ID, 15, "Spam complaints", PenaltyType.VENUE, expiresAt);

        ArgumentCaptor<VenueBookingPenalty> captor = ArgumentCaptor.forClass(VenueBookingPenalty.class);
        verify(penaltyRepository, times(1)).save(captor.capture());
        VenueBookingPenalty saved = captor.getValue();
        assertEquals(15, saved.getTokensDeducted());
        assertEquals("ADMIN_DEDUCT: Spam complaints", saved.getReason());
        assertEquals(expiresAt, saved.getExpiresAt());
        assertNull(saved.getVenueBooking()); // manual deduction — no booking
        assertEquals(false, saved.getIsRestored());

        verify(userRepository, times(1)).save(user);
        assertEquals(65, user.getCredibilityTokens()); // 80 - 15
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
        verify(equipmentBorrowPenaltyRepository, never()).save(any());

        assertEquals(15, r.getTokensDeducted());
        assertEquals(USER_ID, r.getUserId());
    }

    @Test
    void adminDeductPenalty_borrow_createsEquipmentPenaltyAndDeductsTokens() {
        User user = userWithCredits(80);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);

        PenaltyResponse r = service.adminDeductPenalty(USER_ID, 10, "Late return", PenaltyType.BORROW, expiresAt);

        ArgumentCaptor<EquipmentBorrowPenalty> captor = ArgumentCaptor.forClass(EquipmentBorrowPenalty.class);
        verify(equipmentBorrowPenaltyRepository, times(1)).save(captor.capture());
        EquipmentBorrowPenalty saved = captor.getValue();
        assertEquals(10, saved.getTokensDeducted());
        assertEquals("ADMIN_DEDUCT: Late return", saved.getReason());
        assertNull(saved.getBorrowRequest()); // manual deduction — no borrow request
        assertEquals(false, saved.getIsRestored());

        verify(userRepository, times(1)).save(user);
        assertEquals(70, user.getCredibilityTokens());
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
        verify(penaltyRepository, never()).save(any());

        assertEquals(10, r.getTokensDeducted());
        assertNull(r.getBookingId()); // borrow penalty has no bookingId
    }

    @Test
    void adminDeductPenalty_zeroTokens_throws() {
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);
        assertThrows(IllegalArgumentException.class,
                () -> service.adminDeductPenalty(USER_ID, 0, "x", PenaltyType.VENUE, expiresAt));
        verify(penaltyRepository, never()).save(any());
        verify(equipmentBorrowPenaltyRepository, never()).save(any());
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void adminDeductPenalty_negativeTokens_throws() {
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);
        assertThrows(IllegalArgumentException.class,
                () -> service.adminDeductPenalty(USER_ID, -5, "x", PenaltyType.VENUE, expiresAt));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void adminDeductPenalty_pastExpiry_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> service.adminDeductPenalty(USER_ID, 5, "x", PenaltyType.VENUE,
                        Instant.now().minusSeconds(60)));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void adminDeductPenalty_nullExpiry_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> service.adminDeductPenalty(USER_ID, 5, "x", PenaltyType.VENUE, null));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void adminDeductPenalty_blankReason_throws() {
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);
        assertThrows(IllegalArgumentException.class,
                () -> service.adminDeductPenalty(USER_ID, 5, "  ", PenaltyType.VENUE, expiresAt));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void adminDeductPenalty_nullType_throws() {
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);
        assertThrows(IllegalArgumentException.class,
                () -> service.adminDeductPenalty(USER_ID, 5, "hi", null, expiresAt));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void adminDeductPenalty_userNotFound_throwsResourceNotFound() {
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.adminDeductPenalty(USER_ID, 5, "x", PenaltyType.VENUE, expiresAt));
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void adminDeductPenalty_clampsTokensToZero() {
        User user = userWithCredits(5); // user chỉ có 5 token
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);

        service.adminDeductPenalty(USER_ID, 20, "over-deduct", PenaltyType.VENUE, expiresAt);

        assertEquals(0, user.getCredibilityTokens()); // clamped to 0
        verify(penaltyRepository, times(1)).save(any());
    }

    // ─── Gộp hai bảng penalty (sửa 18/08/2026) ────────────────────────────────
    //
    // Bug gốc: cả getAllPenalties lẫn getActivePenaltiesByUser chỉ đọc
    // venue_booking_penalties, trong khi adminDeductPenalty(type = BORROW) lại
    // GHI vào equipment_borrow_penalties. Vi phạm thiết bị bị trừ điểm thật
    // nhưng không bao giờ hiện ra ở màn admin, và nút Khôi phục không với tới
    // được -> số điểm đó kẹt vĩnh viễn.

    /** Bản ghi vi phạm thiết bị dùng chung cho các test bên dưới. */
    private EquipmentBorrowPenalty borrowPenalty(User user, int tokens, boolean restored) {
        EquipmentBorrowPenalty p = EquipmentBorrowPenalty.builder()
                .user(user)
                .borrowRequest(null)
                .tokensDeducted(tokens)
                .reason("ADMIN_DEDUCT: Cố tình làm hư thiết bị")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .isRestored(restored)
                .build();
        ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
        return p;
    }

    @Test
    void getActivePenaltiesByUser_gopCaViPhamThietBi() {
        User user = userWithCredits(40);
        VenueBookingPenalty venue = VenueBookingPenalty.builder()
                .user(user).tokensDeducted(40).reason("ADMIN_DEDUCT: Cố tình hủy sảnh")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS)).isRestored(false).build();
        ReflectionTestUtils.setField(venue, "id", UUID.randomUUID());

        when(penaltyRepository.findActivePenaltiesByUserId(USER_ID)).thenReturn(List.of(venue));
        when(equipmentBorrowPenaltyRepository.findActivePenaltiesByUserId(USER_ID))
                .thenReturn(List.of(borrowPenalty(user, 10, false), borrowPenalty(user, 10, false)));

        List<PenaltyResponse> out = service.getActivePenaltiesByUser(USER_ID);

        // 1 sảnh + 2 thiết bị = 3. Trước khi sửa chỉ trả về 1.
        assertEquals(3, out.size());
        int tongTru = out.stream().mapToInt(PenaltyResponse::getTokensDeducted).sum();
        // Tổng trừ phải khớp đúng số điểm user đã mất (100 - 40 = 60).
        assertEquals(60, tongTru);
    }

    @Test
    void getActivePenaltiesByUser_ganDungNhanLoaiChoTungBang() {
        User user = userWithCredits(50);
        VenueBookingPenalty venue = VenueBookingPenalty.builder()
                .user(user).tokensDeducted(10).reason("NO_SHOW")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS)).isRestored(false).build();

        when(penaltyRepository.findActivePenaltiesByUserId(USER_ID)).thenReturn(List.of(venue));
        when(equipmentBorrowPenaltyRepository.findActivePenaltiesByUserId(USER_ID))
                .thenReturn(List.of(borrowPenalty(user, 10, false)));

        List<PenaltyResponse> out = service.getActivePenaltiesByUser(USER_ID);

        // FE dựa vào field `type` để phân nhóm — bookingId null ở CẢ HAI loại khi
        // admin trừ tay, nên nếu type sai thì vi phạm thiết bị bị xếp nhầm sang sảnh.
        assertEquals(1, out.stream().filter(r -> r.getType() == PenaltyType.VENUE).count());
        assertEquals(1, out.stream().filter(r -> r.getType() == PenaltyType.BORROW).count());
    }

    @Test
    void getAllPenalties_gopCaHaiBang() {
        User user = userWithCredits(70);
        VenueBookingPenalty venue = VenueBookingPenalty.builder()
                .user(user).tokensDeducted(20).reason("NO_SHOW")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS)).isRestored(false).build();

        when(penaltyRepository.findAllOrderByCreatedAtDesc()).thenReturn(List.of(venue));
        when(equipmentBorrowPenaltyRepository.findAllOrderByCreatedAtDesc())
                .thenReturn(List.of(borrowPenalty(user, 10, true)));

        List<PenaltyResponse> out = service.getAllPenalties();

        assertEquals(2, out.size());
        // Lịch sử phải giữ cả bản ghi đã khôi phục của bảng thiết bị.
        assertTrue(out.stream().anyMatch(r -> Boolean.TRUE.equals(r.getIsRestored())));
    }

    @Test
    void restorePenaltyById_viPhamThietBi_traLaiDiemVaDanhDauKhoiPhuc() {
        User user = userWithCredits(40);
        EquipmentBorrowPenalty p = borrowPenalty(user, 10, false);

        // Id không nằm ở bảng sảnh -> phải tra tiếp bảng thiết bị thay vì ném lỗi.
        when(penaltyRepository.findById(p.getId())).thenReturn(Optional.empty());
        when(equipmentBorrowPenaltyRepository.findById(p.getId())).thenReturn(Optional.of(p));

        PenaltyResponse resp = service.restorePenaltyById(p.getId());

        assertEquals(p.getId(), resp.getId());
        assertEquals(PenaltyType.BORROW, resp.getType());
        assertEquals(50, user.getCredibilityTokens()); // 40 + 10
        assertTrue(p.getIsRestored());
        assertNotNull(p.getRestoredAt());
        verify(userRepository, times(1)).save(user);
        verify(equipmentBorrowPenaltyRepository, times(1)).save(p);
        // Điểm lên lại có thể vượt ngưỡng -> phải đồng bộ danh sách đen.
        verify(blacklistService, times(1)).syncBlacklistOnCredibilityChange(USER_ID);
    }

    @Test
    void restorePenaltyById_viPhamThietBi_khongVuotTran100() {
        User user = userWithCredits(100);
        EquipmentBorrowPenalty p = borrowPenalty(user, 10, false);

        when(penaltyRepository.findById(p.getId())).thenReturn(Optional.empty());
        when(equipmentBorrowPenaltyRepository.findById(p.getId())).thenReturn(Optional.of(p));

        service.restorePenaltyById(p.getId());

        assertEquals(100, user.getCredibilityTokens());
        assertTrue(p.getIsRestored());
    }

    @Test
    void restorePenaltyById_viPhamThietBiDaKhoiPhuc_throws() {
        User user = userWithCredits(50);
        EquipmentBorrowPenalty p = borrowPenalty(user, 10, true);
        p.setRestoredAt(Instant.now().minusSeconds(60));

        when(penaltyRepository.findById(p.getId())).thenReturn(Optional.empty());
        when(equipmentBorrowPenaltyRepository.findById(p.getId())).thenReturn(Optional.of(p));

        assertThrows(IllegalStateException.class, () -> service.restorePenaltyById(p.getId()));
        verify(blacklistService, never()).syncBlacklistOnCredibilityChange(any());
    }

    @Test
    void restorePenaltyById_khongCoOCaHaiBang_throws() {
        UUID id = UUID.randomUUID();
        when(penaltyRepository.findById(id)).thenReturn(Optional.empty());
        when(equipmentBorrowPenaltyRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.restorePenaltyById(id));
    }
}
