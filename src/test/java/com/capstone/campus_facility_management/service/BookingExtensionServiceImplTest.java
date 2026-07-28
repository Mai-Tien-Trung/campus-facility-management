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
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.impl.BookingExtensionServiceImpl;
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
}
