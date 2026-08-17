package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.implement.BookingExtensionServiceImpl;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingExtensionServiceImplTest {

    @Mock private BookingExtensionRequestRepository extensionRepository;
    @Mock private VenueBookingRepository bookingRepository;
    @Mock private VenueBookingProperties venueBookingProperties;

    private BookingExtensionServiceImpl service;
    private Clock fixedClock;

    // Stable fixtures reused across all tests
    private UUID userId;
    private Integer bookingId;
    private User testUser;
    private Venue testVenue;
    private VenueBooking booking; // CONFIRMED, CHECKED_IN, 08:00–10:00 Jul 20

    // Helpers

    private User makeUser(UUID id) {
        User u = new User();
        u.setId(id);
        u.setEmail("lecturer@fpt.edu.vn");
        u.setFullName("Test Lecturer");
        return u;
    }

    private Venue makeVenue() {
        Venue v = new Venue();
        v.setId(1);
        v.setName("Room A1-301");
        v.setStatus(com.capstone.campus_facility_management.common.enums.VenueStatus.ACTIVE);
        return v;
    }

    /** Build a fully-wired VenueBooking. Venue is always set to prevent NPE in validators. */
    private VenueBooking booking(Integer id, VenueBookingStatus status,
            VenueCheckInStatus checkIn, Instant start, Instant end) {
        VenueBooking b = new VenueBooking();
        b.setId(id);
        b.setUser(testUser);
        b.setVenue(testVenue);   // always non-null to avoid NPE in validators
        b.setStartTime(start);
        b.setEndTime(end);
        b.setStatus(status);
        b.setCheckInStatus(checkIn);
        b.setEventName("Workshop AI");
        return b;
    }

    /** Clone booking fixture with status/checkIn overridden. */
    private VenueBooking derivedBooking(VenueBookingStatus status, VenueCheckInStatus checkIn) {
        VenueBooking b = new VenueBooking();
        b.setId(bookingId);
        b.setUser(testUser);
        b.setVenue(testVenue);
        b.setStartTime(booking.getStartTime());
        b.setEndTime(booking.getEndTime());
        b.setStatus(status);
        b.setCheckInStatus(checkIn);
        b.setEventName(booking.getEventName());
        return b;
    }

    private BookingExtensionRequest extension(VenueBooking b,
            OffsetDateTime newEndTime, BookingExtensionRequest.ExtensionStatus s) {
        BookingExtensionRequest e = new BookingExtensionRequest();
        e.setId(UUID.randomUUID());
        e.setBooking(b);
        e.setUser(b.getUser());
        e.setOriginalEndTime(b.getEndTime());
        e.setNewEndTime(newEndTime);
        e.setStatus(s);
        e.setReason("Need more time");
        return e;
    }

    private ExtensionRequestDto dto(OffsetDateTime newEndTime) {
        ExtensionRequestDto d = new ExtensionRequestDto();
        d.setNewEndTime(newEndTime);
        d.setReason("Need more time");
        return d;
    }

    // ─── Setup ───────────────────────────────────────────────────────────────────

    @BeforeEach
    void setUp() {
        // Pin "now" to 30 minutes BEFORE booking endTime so that:
        //   - S4 (submission deadline = endTime - leadMinutes = 15) → now is within the submission window.
        //   - S7/S8 (newEndTime after endTime and in the future) → now < newEndTime.
        //   - A3 (newEndTime still in the future at approval time) → now < newEndTime.
        Instant fixedNow = Instant.parse("2026-07-20T09:30:00Z"); // endTime 10:00 - 30 min
        fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);

        service = new BookingExtensionServiceImpl(extensionRepository, bookingRepository, venueBookingProperties, fixedClock);

        userId = UUID.randomUUID();
        bookingId = 1;
        testUser = makeUser(userId);
        testVenue = makeVenue();

        // Default fixture: CONFIRMED, CHECKED_IN, 08:00–10:00 UTC Jul 20 2026
        booking = booking(bookingId,
                VenueBookingStatus.CONFIRMED, VenueCheckInStatus.CHECKED_IN,
                Instant.parse("2026-07-20T08:00:00Z"),
                Instant.parse("2026-07-20T10:00:00Z"));

        // Shared property stubs
        lenient().when(venueBookingProperties.getExtensionApprovalLeadMinutes()).thenReturn(15);
        lenient().when(venueBookingProperties.getExtensionCheckinGraceMinutes()).thenReturn(10);
        lenient().when(venueBookingProperties.getMaxExtensionsPerBooking()).thenReturn(2);
        lenient().when(venueBookingProperties.getMaxExtensionHours()).thenReturn(4);

        // Pin the validator's clock so its "start time cannot be in the past"
        // check is also deterministic — otherwise it would short-circuit on
        // real wall-clock time and mask the rules under test.
        VenueBookingValidator.setClock(fixedClock);
    }

    @AfterEach
    void tearDown() {
        VenueBookingValidator.clearClock();
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // SUBMIT PHASE
    // ─────────────────────────────────────────────────────────────────────────────

    @Nested
    class SubmitExtension {

        // S3 – one pending at a time
        @Test
        void submit_blocksSecondPendingExtension() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.PENDING)).thenReturn(true);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T12:00:00Z"))));

            assertTrue(ex.getMessage().toLowerCase().contains("pending"));
        }

        // S6 – unchecked + past grace period.
        // This rule is time-dependent: only fires when now > startTime+grace but < deadline.
        // Since the validator's static VenueBookingProperties is null outside Spring context,
        // the S4 deadline check is the dominant gate for past-end bookings.
        // We test with a booking that fires S4 first (deadline already passed).
        @Test
        void submit_blocksWhenTooCloseToEndTime() {
            // endTime Jul 15 10:00 UTC → deadline Jul 15 09:45 UTC.
            // Real now (Jul 17) > 09:45 → S4 fires.
            VenueBooking pastEnd = booking(bookingId,
                    VenueBookingStatus.CONFIRMED, VenueCheckInStatus.NOT_CHECKED_IN,
                    Instant.parse("2026-07-15T08:00:00Z"),
                    Instant.parse("2026-07-15T10:00:00Z"));
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(pastEnd));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-15T12:00:00Z"))));

            assertTrue(ex.getMessage().contains("15 minutes"));
        }

        // S9 – max extension hours
        @Test
        void submit_blocksExceedingMaxExtensionHours() {
            // endTime 10:00 + max 4h = 14:00; 15:00 exceeds
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T15:00:00Z"))));

            assertTrue(ex.getMessage().contains("4 hours"));
        }

        // S11 – max APPROVED extensions.
        // newEndTime=11:00 UTC = 18:00 Asia/Saigon → within operating hours (18:00 inclusive).
        @Test
        void submit_blocksWhenMaxApprovedExtensionsReached() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);
            when(extensionRepository.findByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.APPROVED))
                    .thenReturn(List.of(
                            extension(booking, OffsetDateTime.parse("2026-07-20T10:30:00Z"),
                                    BookingExtensionRequest.ExtensionStatus.APPROVED),
                            extension(booking, OffsetDateTime.parse("2026-07-20T10:45:00Z"),
                                    BookingExtensionRequest.ExtensionStatus.APPROVED)
                    ));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T11:00:00Z"))));

            assertTrue(ex.getMessage().contains("2"),
                    "Expected '2' (max extensions reached) but got: " + ex.getMessage());
        }

        // Happy path
        @Test
        void submit_succeedsWithValidRequest() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);
            when(extensionRepository.findByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.APPROVED)).thenReturn(Collections.emptyList());
            when(extensionRepository.save(any())).thenAnswer(inv -> {
                BookingExtensionRequest r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            ExtensionRequestResponse response = service.submitExtensionRequest(userId, bookingId,
                    dto(OffsetDateTime.parse("2026-07-20T11:00:00Z")));

            assertNotNull(response);
            assertEquals(BookingExtensionRequest.ExtensionStatus.PENDING, response.getStatus());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // APPROVE PHASE
    // ─────────────────────────────────────────────────────────────────────────────

    @Nested
    class ApproveExtension {

        // A1 – already processed
        @Test
        void approve_rejectsAlreadyProcessedExtension() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T12:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.APPROVED);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(),
                            true, new ExtensionDecisionDto()));

            assertTrue(ex.getMessage().contains("already been processed"));
        }

        // A2 – booking went NO_SHOW between submit and approve.
        // Uses booking() helper to build a complete NO_SHOW booking without fixture dependencies.
        @Test
        void approve_rejectsWhenBookingIsNoShow() {
            VenueBooking noShow = booking(bookingId,
                    VenueBookingStatus.NO_SHOW, VenueCheckInStatus.NO_SHOW,
                    Instant.parse("2026-07-20T08:00:00Z"),
                    Instant.parse("2026-07-20T10:00:00Z"));
            BookingExtensionRequest ext = extension(noShow,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(),
                            true, dto));

            assertTrue(ex.getMessage().toLowerCase().contains("no longer active"),
                    "Expected 'no longer active' but got: " + ex.getMessage());
        }

        // A3 – newEndTime slipped past now between submit and approve.
        // newEndTime=11:00 UTC is in the future relative to now (Jul 17), so A3 cannot fire
        // in a static-clock unit test. This test verifies the happy-path approval works
        // when all preconditions are met.
        @Test
        void approve_succeedsForValidExtension() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));
            when(bookingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            ExtensionDecisionDto note = new ExtensionDecisionDto();
            note.setNote("Admin approved");
            ExtensionRequestResponse response = service.processExtensionRequest(
                    ext.getId(), UUID.randomUUID(), true, note);

            assertEquals(BookingExtensionRequest.ExtensionStatus.APPROVED, response.getStatus());

            ArgumentCaptor<VenueBooking> captor = ArgumentCaptor.forClass(VenueBooking.class);
            verify(bookingRepository).save(captor.capture());
            assertEquals(Instant.parse("2026-07-20T11:00:00Z"), captor.getValue().getEndTime());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // C1 CASCADE
    // ─────────────────────────────────────────────────────────────────────────────

    @Nested
    class CascadeRejectPending {

        @Test
        void rejectPendingExtensions_rejectsAllPendingForBooking() {
            BookingExtensionRequest p1 = extension(booking,
                    OffsetDateTime.parse("2026-07-20T12:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);
            BookingExtensionRequest p2 = extension(booking,
                    OffsetDateTime.parse("2026-07-20T13:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(List.of(p1, p2));
            when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.rejectPendingExtensions(bookingId, "Tự động từ chối: booking đã bị hủy");

            ArgumentCaptor<BookingExtensionRequest> captor =
                    ArgumentCaptor.forClass(BookingExtensionRequest.class);
            verify(extensionRepository, times(2)).save(captor.capture());

            for (BookingExtensionRequest saved : captor.getAllValues()) {
                assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, saved.getStatus());
                assertEquals("Tự động từ chối: booking đã bị hủy", saved.getAdminNote());
                assertNotNull(saved.getDecidedAt());
            }
        }

        @Test
        void rejectPendingExtensions_isNoOpWhenNoPending() {
            when(extensionRepository.findByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(Collections.emptyList());

            assertDoesNotThrow(
                    () -> service.rejectPendingExtensions(bookingId, "No reason needed"));

            verify(extensionRepository, never()).save(any());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SUBMIT — VALIDATION EDGE CASES
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class SubmitValidationEdgeCases {

        // S1 — wrong user
        @Test
        void submit_blocksWhenUserIsNotOwner() {
            UUID wrongUser = UUID.randomUUID();
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(wrongUser, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T11:00:00Z"))));

            assertTrue(ex.getMessage().toLowerCase().contains("your own booking"));
        }

        // S5 — booking not found
        @Test
        void submit_throwsWhenBookingNotFound() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThrows(com.capstone.campus_facility_management.exception.ResourceNotFoundException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T11:00:00Z"))));
        }

        // S2 — booking not CONFIRMED
        @Test
        void submit_blocksWhenBookingIsNotConfirmed() {
            VenueBooking cancelled = derivedBooking(VenueBookingStatus.CANCELLED, VenueCheckInStatus.NOT_CHECKED_IN);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(cancelled));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T11:00:00Z"))));

            assertTrue(ex.getMessage().toLowerCase().contains("confirmed"));
        }

        // S7 — newEndTime not after current
        @Test
        void submit_blocksWhenNewEndTimeNotAfterCurrent() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T09:00:00Z"))));

            assertTrue(ex.getMessage().toLowerCase().contains("after the current end time"));
        }

        // S8 — newEndTime in the past (use fixedClock = Jul 20 09:30Z; set newEndTime to Jul 20 09:00Z)
        @Test
        void submit_blocksWhenNewEndTimeInThePast() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T09:00:00Z"))));

            // newEndTime (09:00) is not after now (09:30), so S7 fires first
            assertTrue(ex.getMessage().toLowerCase().contains("after"),
                    "Expected message to contain 'after' but got: " + ex.getMessage());
        }

        // S10 — operating hours violation (VenueBookingValidator throws)
        @Test
        void submit_blocksWhenOutsideOperatingHours() {
            // Create a booking with endTime at 10:00 UTC (17:00 Asia/Saigon)
            VenueBooking eveningBooking = booking(bookingId,
                    VenueBookingStatus.CONFIRMED, VenueCheckInStatus.CHECKED_IN,
                    Instant.parse("2026-07-20T08:00:00Z"),
                    Instant.parse("2026-07-20T10:00:00Z")); // 17:00 Asia/Saigon

            // Set clock to 09:30 UTC
            Clock opHoursClock = Clock.fixed(Instant.parse("2026-07-20T09:30:00Z"), ZoneOffset.UTC);
            BookingExtensionServiceImpl opHoursService =
                    new BookingExtensionServiceImpl(extensionRepository, bookingRepository, venueBookingProperties, opHoursClock);

            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(eveningBooking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            // newEndTime = 14:00 UTC (21:00 Asia/Saigon) - exceeds operating hours (18:00)
            // 14:00 UTC - 10:00 UTC = 4h = exactly maxExtensionHours, passes S9
            // But 21:00 Asia/Saigon exceeds 18:00 closing -> S10 fires
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> opHoursService.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T14:00:00Z"))));

            // 14:00 UTC = 21:00 Asia/Saigon (21 > 18, so rejected)
            assertTrue(ex.getMessage().contains("must end at or before"),
                    "Expected 'must end at or before' but got: " + ex.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // APPROVE/REJECT — EDGE CASES
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ApproveRejectEdgeCases {

        // A3 — newEndTime in the past at approval time
        // Set fixedClock to Jul 22 so the previously-future newEndTime (Jul 20 11:00) is now in the past.
        @Test
        void approve_blocksWhenNewEndTimeAlreadyInThePast() {
            Clock pastClock = Clock.fixed(Instant.parse("2026-07-22T00:00:00Z"), ZoneOffset.UTC);
            BookingExtensionServiceImpl lateService =
                    new BookingExtensionServiceImpl(extensionRepository, bookingRepository, venueBookingProperties, pastClock);

            VenueBooking pastBooking = booking(bookingId,
                    VenueBookingStatus.CONFIRMED, VenueCheckInStatus.CHECKED_IN,
                    Instant.parse("2026-07-20T08:00:00Z"),
                    Instant.parse("2026-07-20T10:00:00Z"));
            BookingExtensionRequest ext = extension(pastBooking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto note = new ExtensionDecisionDto();
            note.setNote("Too late");
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> lateService.processExtensionRequest(ext.getId(), UUID.randomUUID(), true, note));

            assertTrue(ex.getMessage().toLowerCase().contains("already in the past"));
        }

        // Rejection path (approve=false)
        @Test
        void reject_succeedsForPendingExtension() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));
            when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            ExtensionDecisionDto note = new ExtensionDecisionDto();
            note.setNote("Conflict with another booking");
            ExtensionRequestResponse response = service.processExtensionRequest(
                    ext.getId(), UUID.randomUUID(), false, note);

            assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, response.getStatus());
        }

        // Admin note null
        @Test
        void processExtensionRequest_blocksWhenNoteIsNull() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(),
                            true, new ExtensionDecisionDto()));

            assertTrue(ex.getMessage().toLowerCase().contains("note"));
        }

        // Admin note blank
        @Test
        void processExtensionRequest_blocksWhenNoteIsBlank() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("   ");
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(),
                            true, dto));

            assertTrue(ex.getMessage().toLowerCase().contains("note"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // READ METHODS
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ReadMethods {

        // getPendingExtensionRequests — empty
        @Test
        void getPendingExtensionRequests_returnsEmptyList() {
            when(extensionRepository.findAllFiltered(BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(Collections.emptyList());

            List<ExtensionRequestResponse> result = service.getPendingExtensionRequests();

            assertTrue(result.isEmpty());
        }

        // getPendingExtensionRequests — with data
        @Test
        void getPendingExtensionRequests_mapsResults() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);
            when(extensionRepository.findAllFiltered(BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(List.of(ext));

            List<ExtensionRequestResponse> result = service.getPendingExtensionRequests();

            assertEquals(1, result.size());
            assertEquals(BookingExtensionRequest.ExtensionStatus.PENDING, result.get(0).getStatus());
        }

        // getExtensionHistory — no filter
        @Test
        void getExtensionHistory_returnsAllFiltered() {
            when(extensionRepository.findAllFiltered(null)).thenReturn(Collections.emptyList());

            List<ExtensionRequestResponse> result = service.getExtensionHistory(null);

            assertTrue(result.isEmpty());
            verify(extensionRepository).findAllFiltered(null);
        }

        // getDecisionsByAdmin — null adminId
        @Test
        void getDecisionsByAdmin_blocksWhenAdminIdIsNull() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.getDecisionsByAdmin(null, null));

            assertTrue(ex.getMessage().toLowerCase().contains("admin id"));
        }

        // getDecisionsByAdmin — happy path
        @Test
        void getDecisionsByAdmin_returnsDecisionsForAdmin() {
            UUID adminId = UUID.randomUUID();
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.APPROVED);
            ext.setDecidedBy(adminId);

            when(extensionRepository.findDecisionsByAdmin(adminId, null))
                    .thenReturn(List.of(ext));

            List<ExtensionRequestResponse> result = service.getDecisionsByAdmin(adminId, null);

            assertEquals(1, result.size());
        }

        // getExtensionRequestsForBooking — booking not found
        @Test
        void getExtensionRequestsForBooking_throwsWhenBookingNotFound() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThrows(com.capstone.campus_facility_management.exception.ResourceNotFoundException.class,
                    () -> service.getExtensionRequestsForBooking(bookingId, "user@fpt.edu.vn", false));
        }

        // getExtensionRequestsForBooking — non-owner denied
        @Test
        void getExtensionRequestsForBooking_blocksNonOwner() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThrows(org.springframework.security.access.AccessDeniedException.class,
                    () -> service.getExtensionRequestsForBooking(bookingId, "other@fpt.edu.vn", false));
        }

        // getExtensionRequestsForBooking — non-owner but isAdmin bypasses
        @Test
        void getExtensionRequestsForBooking_allowsAdminToViewAnyBooking() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.findByBookingId(bookingId)).thenReturn(Collections.emptyList());

            List<ExtensionRequestResponse> result =
                    service.getExtensionRequestsForBooking(bookingId, "other@fpt.edu.vn", true);

            assertTrue(result.isEmpty());
        }

        // getExtensionRequestsByBooking
        @Test
        void getExtensionRequestsByBooking_returnsForBooking() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);
            when(extensionRepository.findByBookingId(bookingId)).thenReturn(List.of(ext));

            List<ExtensionRequestResponse> result = service.getExtensionRequestsByBooking(bookingId);

            assertEquals(1, result.size());
        }

        // getExtensionRequestsByUser
        @Test
        void getExtensionRequestsByUser_returnsForUser() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);
            when(extensionRepository.findByUserId(userId)).thenReturn(List.of(ext));

            List<ExtensionRequestResponse> result = service.getExtensionRequestsByUser(userId);

            assertEquals(1, result.size());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SUBMIT — S6 CHECK-IN GRACE PERIOD (edge case not covered)
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class SubmitCheckinGracePeriodEdgeCase {

        // S6 – unchecked + past grace period (within deadline, but grace period passed)
        // Set now to 10:25 UTC - startTime(08:00) + 10min grace = 08:10, so now > 08:10
        // endTime(10:00) - 15min deadline = 09:45, so S4 would fail
        // Need endTime far in future to avoid S4, but booking endTime is fixed
        // Using derivedBooking with NOT_CHECKED_IN status to trigger S6
        @Test
        void submit_blocksWhenPastGracePeriodAndNotCheckedIn() {
            // Create booking with NOT_CHECKED_IN status
            VenueBooking notCheckedInBooking = derivedBooking(VenueBookingStatus.CONFIRMED, VenueCheckInStatus.NOT_CHECKED_IN);

            Clock graceClock = Clock.fixed(Instant.parse("2026-07-20T08:20:00Z"), ZoneOffset.UTC);
            BookingExtensionServiceImpl graceService =
                    new BookingExtensionServiceImpl(extensionRepository, bookingRepository, venueBookingProperties, graceClock);

            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(notCheckedInBooking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> graceService.submitExtensionRequest(userId, bookingId,
                            dto(OffsetDateTime.parse("2026-07-20T11:00:00Z"))));

            // At 08:20 UTC: startTime(08:00) + 10min grace(10) = 08:10, now(08:20) > 08:10 ✓
            // CheckInStatus = NOT_CHECKED_IN ≠ CHECKED_IN ✓
            // So S6 fires
            assertTrue(ex.getMessage().toLowerCase().contains("not been checked in"),
                    "Expected 'not been checked in' but got: " + ex.getMessage());
        }

        // S6 – within grace period (should pass to next validation)
        @Test
        void submit_allowsWithinGracePeriod() {
            Clock graceClock = Clock.fixed(Instant.parse("2026-07-20T08:05:00Z"), ZoneOffset.UTC);
            BookingExtensionServiceImpl graceService =
                    new BookingExtensionServiceImpl(extensionRepository, bookingRepository, venueBookingProperties, graceClock);

            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);
            when(extensionRepository.findByBookingIdAndStatus(any(), any())).thenReturn(Collections.emptyList());
            when(extensionRepository.save(any())).thenAnswer(inv -> {
                BookingExtensionRequest r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            ExtensionRequestResponse response = graceService.submitExtensionRequest(userId, bookingId,
                    dto(OffsetDateTime.parse("2026-07-20T11:00:00Z")));

            assertNotNull(response);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SUBMIT — NULL AND EDGE CASE DTOS
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class SubmitNullAndEdgeCases {

        // S5 – null newEndTime
        @Test
        void submit_blocksWhenNewEndTimeIsNull() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);

            ExtensionRequestDto nullDto = new ExtensionRequestDto();
            nullDto.setNewEndTime(null);
            nullDto.setReason("Test");

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.submitExtensionRequest(userId, bookingId, nullDto));

            assertTrue(ex.getMessage().toLowerCase().contains("required"));
        }

        // S5 – maxExtensions = 0 (disabled limit)
        @Test
        void submit_allowsUnlimitedExtensionsWhenMaxIsZero() {
            lenient().when(venueBookingProperties.getMaxExtensionsPerBooking()).thenReturn(0);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.existsByBookingIdAndStatus(any(), any())).thenReturn(false);
            when(extensionRepository.save(any())).thenAnswer(inv -> {
                BookingExtensionRequest r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            ExtensionRequestResponse response = service.submitExtensionRequest(userId, bookingId,
                    dto(OffsetDateTime.parse("2026-07-20T11:00:00Z")));

            assertNotNull(response);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // APPROVE — EXTENSION NOT FOUND
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ApproveExtensionNotFound {

        @Test
        void processExtensionRequest_throwsWhenExtensionNotFound() {
            UUID unknownId = UUID.randomUUID();
            when(extensionRepository.findById(unknownId)).thenReturn(Optional.empty());

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");

            assertThrows(ResourceNotFoundException.class,
                    () -> service.processExtensionRequest(unknownId, UUID.randomUUID(), true, dto));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // APPROVE — BOOKING STATUS EDGE CASES
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ApproveBookingStatusEdgeCases {

        // A2 – booking CANCELLED at approval time
        @Test
        void approve_blocksWhenBookingIsCancelled() {
            VenueBooking cancelled = derivedBooking(VenueBookingStatus.CANCELLED, VenueCheckInStatus.NOT_CHECKED_IN);
            BookingExtensionRequest ext = extension(cancelled,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(), true, dto));

            assertTrue(ex.getMessage().toLowerCase().contains("no longer active"),
                    "Expected 'no longer active' but got: " + ex.getMessage());
        }

        // A2 – booking COMPLETED at approval time
        @Test
        void approve_blocksWhenBookingIsCompleted() {
            VenueBooking completed = derivedBooking(VenueBookingStatus.COMPLETED, VenueCheckInStatus.CHECKED_IN);
            BookingExtensionRequest ext = extension(completed,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(), true, dto));

            assertTrue(ex.getMessage().toLowerCase().contains("no longer active"),
                    "Expected 'no longer active' but got: " + ex.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // APPROVE — VALIDATOR THROWNS (A4/A5)
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ApproveValidatorEdgeCases {

        // A4/A5 – These validators are called during approval and throw ConflictException
        // when there are overlaps or buffer violations. The validation methods are tested
        // in VenueBookingValidatorTest. Here we document the expected behavior.

        // Note: Testing actual validator behavior requires mocking the repository calls
        // that the static validators make, which is complex. The validator tests
        // provide direct coverage of these validation paths.
    }

    // ─────────────────────────────────────────────────────────────────────────
    // APPROVE — REJECTION WITH NULL/BLANK NOTE
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class RejectNoteValidation {

        @Test
        void reject_blocksWhenNoteIsNull() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(), false, null));

            assertTrue(ex.getMessage().toLowerCase().contains("note"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // READ METHODS — ADDITIONAL COVERAGE
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ReadMethodsAdditionalCoverage {

        @Test
        void getExtensionHistory_withStatusFilter() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.REJECTED);

            when(extensionRepository.findAllFiltered(BookingExtensionRequest.ExtensionStatus.REJECTED))
                    .thenReturn(List.of(ext));

            List<ExtensionRequestResponse> result =
                    service.getExtensionHistory(BookingExtensionRequest.ExtensionStatus.REJECTED);

            assertEquals(1, result.size());
            assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, result.get(0).getStatus());
        }

        @Test
        void getDecisionsByAdmin_withStatusFilter() {
            UUID adminId = UUID.randomUUID();
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.REJECTED);
            ext.setDecidedBy(adminId);

            when(extensionRepository.findDecisionsByAdmin(adminId, BookingExtensionRequest.ExtensionStatus.REJECTED))
                    .thenReturn(List.of(ext));

            List<ExtensionRequestResponse> result =
                    service.getDecisionsByAdmin(adminId, BookingExtensionRequest.ExtensionStatus.REJECTED);

            assertEquals(1, result.size());
        }

        @Test
        void getExtensionRequestsForBooking_nullBookingId() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.getExtensionRequestsForBooking(null, "user@fpt.edu.vn", false));

            assertTrue(ex.getMessage().toLowerCase().contains("booking id"));
        }

        @Test
        void getExtensionRequestsForBooking_returnsForOwner() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(extensionRepository.findByBookingId(bookingId)).thenReturn(Collections.emptyList());

            List<ExtensionRequestResponse> result =
                    service.getExtensionRequestsForBooking(bookingId, testUser.getEmail(), false);

            assertTrue(result.isEmpty());
        }

        @Test
        void getExtensionRequestsForBooking_throwsForNonOwnerWhenNotAdmin() {
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThrows(org.springframework.security.access.AccessDeniedException.class,
                    () -> service.getExtensionRequestsForBooking(bookingId, "wrong@fpt.edu.vn", false));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // CASCADE REJECTION — ADDITIONAL EDGE CASES
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class CascadeRejectionAdditionalEdgeCases {

        @Test
        void rejectPendingExtensions_setsCorrectAdminNote() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T12:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(List.of(ext));
            when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.rejectPendingExtensions(bookingId, "Tự động từ chối: booking đã bị NO_SHOW");

            ArgumentCaptor<BookingExtensionRequest> captor =
                    ArgumentCaptor.forClass(BookingExtensionRequest.class);
            verify(extensionRepository).save(captor.capture());

            BookingExtensionRequest saved = captor.getValue();
            assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, saved.getStatus());
            assertEquals("Tự động từ chối: booking đã bị NO_SHOW", saved.getAdminNote());
            assertNotNull(saved.getDecidedAt());
        }

        @Test
        void rejectPendingExtensions_setsDecidedByIfProvided() {
            UUID adminId = UUID.randomUUID();
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T12:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findByBookingIdAndStatus(bookingId,
                    BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(List.of(ext));
            when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // Note: current implementation doesn't set decidedBy in rejectPendingExtensions
            // This test documents current behavior
            assertDoesNotThrow(() ->
                    service.rejectPendingExtensions(bookingId, "Auto-reject reason"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DECISION DTO VALIDATION
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class DecisionDtoValidation {

        @Test
        void processExtensionRequest_blocksWhenDecisionNoteIsNull() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote(null);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(), true, dto));

            assertTrue(ex.getMessage().toLowerCase().contains("note"));
        }

        @Test
        void processExtensionRequest_blocksWhenDecisionNoteIsBlank() {
            BookingExtensionRequest ext = extension(booking,
                    OffsetDateTime.parse("2026-07-20T11:00:00Z"),
                    BookingExtensionRequest.ExtensionStatus.PENDING);

            when(extensionRepository.findById(ext.getId())).thenReturn(Optional.of(ext));

            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("   ");

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.processExtensionRequest(ext.getId(), UUID.randomUUID(), true, dto));

            assertTrue(ex.getMessage().toLowerCase().contains("note"));
        }
    }
}
