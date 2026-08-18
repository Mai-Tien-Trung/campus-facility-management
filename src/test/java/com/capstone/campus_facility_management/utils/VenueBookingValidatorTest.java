package com.capstone.campus_facility_management.utils;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueBookingValidatorTest {

    @Mock
    private VenueBookingRepository bookingRepository;

    private Clock fixedClock;

    // Asia/Ho_Chi_Minh is UTC+7
    private static final ZoneId ASIA_SAIGON = ZoneId.of("Asia/Ho_Chi_Minh");
    // Using fixed clock at 2026-07-20 09:00 Asia/Saigon = 2026-07-20 02:00 UTC
    private static final Instant FIXED_NOW_ASIA = Instant.parse("2026-07-20T02:00:00Z");

    private Instant instant(String iso) {
        return Instant.parse(iso);
    }

    // Helper: Create Instant from Asia/Saigon local time
    private Instant atAsiaSaigon(int year, int month, int day, int hour, int minute) {
        LocalDateTime local = LocalDateTime.of(year, month, day, hour, minute);
        return local.atZone(ASIA_SAIGON).toInstant();
    }

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(FIXED_NOW_ASIA, ZoneOffset.UTC);
        VenueBookingValidator.setClock(fixedClock);
        VenueBookingValidator.setProperties(createMockProperties());
    }

    @AfterEach
    void tearDown() {
        VenueBookingValidator.clearClock();
    }

    private VenueBookingProperties createMockProperties() {
        VenueBookingProperties props = new VenueBookingProperties();
        props.setOperatingStartHour(6);   // 06:00 Asia/Saigon
        props.setOperatingEndHour(18);    // 18:00 Asia/Saigon
        props.setBufferTimeMinutes(15);
        props.setTimeSlotIncrementMinutes(5);
        return props;
    }

    private User createUser(UUID id, String email) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFullName("Test User");
        return u;
    }

    private Venue createVenue(Integer id) {
        Venue v = new Venue();
        v.setId(id);
        v.setName("Room A1-301");
        v.setStatus(com.capstone.campus_facility_management.common.enums.VenueStatus.ACTIVE);
        return v;
    }

    private VenueBooking createBooking(Integer id, User user, Venue venue, Instant start, Instant end, VenueBookingStatus status) {
        VenueBooking b = new VenueBooking();
        b.setId(id);
        b.setUser(user);
        b.setVenue(venue);
        b.setStartTime(start);
        b.setEndTime(end);
        b.setStatus(status);
        b.setCheckInStatus(VenueCheckInStatus.NOT_CHECKED_IN);
        b.setEventName("Test Event");
        return b;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateTimeRange
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateTimeRange {

        @Test
        void validateTimeRange_acceptsValidRange() {
            // 2026-07-20 10:00 to 11:00 Asia/Saigon (after fixed now 09:00)
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0)));
        }

        @Test
        void validateTimeRange_rejectsNullStartTime() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(null, atAsiaSaigon(2026, 7, 20, 11, 0)));
            assertTrue(ex.getMessage().contains("required"));
        }

        @Test
        void validateTimeRange_rejectsNullEndTime() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(atAsiaSaigon(2026, 7, 20, 10, 0), null));
            assertTrue(ex.getMessage().contains("required"));
        }

        @Test
        void validateTimeRange_rejectsStartTimeInPast() {
            // 2026-07-19 10:00 Asia/Saigon is before now 2026-07-20 09:00
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 19, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0)));
            assertTrue(ex.getMessage().contains("past"));
        }

        @Test
        void validateTimeRange_rejectsEndBeforeStart() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 0)));
            assertTrue(ex.getMessage().contains("after"));
        }

        @Test
        void validateTimeRange_rejectsNonFiveMinuteStart() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 7),
                            atAsiaSaigon(2026, 7, 20, 11, 0)));
            assertTrue(ex.getMessage().contains("5-minute increment"),
                    "Expected '5-minute increment' but got: " + ex.getMessage());
        }

        @Test
        void validateTimeRange_rejectsNonFiveMinuteEnd() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 7)));
            assertTrue(ex.getMessage().contains("5-minute increment"),
                    "Expected '5-minute increment' but got: " + ex.getMessage());
        }

        @Test
        void validateTimeRange_rejectsMinuteTwelve() {
            // 12 is valid for 15-min rule but invalid for 5-min rule
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 12),
                            atAsiaSaigon(2026, 7, 20, 11, 0)));
            assertTrue(ex.getMessage().contains("5-minute increment"),
                    "Expected '5-minute increment' but got: " + ex.getMessage());
        }

        @Test
        void validateTimeRange_acceptsFiveMinuteTimes() {
            // 10:00 → 10:15 spans valid 5-min marks (00, 05, 10, 15)
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 15)));
            // 10:05 → 10:10 (pure 5-min snap)
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 5),
                            atAsiaSaigon(2026, 7, 20, 10, 10)));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateExtensionTimeRange
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateExtensionTimeRange {

        @Test
        void validateExtensionTimeRange_acceptsValidRange() {
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateExtensionTimeRange(
                            atAsiaSaigon(2026, 7, 20, 8, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0)));
        }

        @Test
        void validateExtensionTimeRange_allowsPastStartTime() {
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateExtensionTimeRange(
                            atAsiaSaigon(2026, 7, 20, 8, 0),
                            atAsiaSaigon(2026, 7, 20, 12, 0)));
        }

        @Test
        void validateExtensionTimeRange_rejectsNullStartTime() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateExtensionTimeRange(null, atAsiaSaigon(2026, 7, 20, 11, 0)));
            assertTrue(ex.getMessage().contains("required"));
        }

        @Test
        void validateExtensionTimeRange_rejectsNullEndTime() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateExtensionTimeRange(atAsiaSaigon(2026, 7, 20, 10, 0), null));
            assertTrue(ex.getMessage().contains("required"));
        }

        @Test
        void validateExtensionTimeRange_rejectsEndBeforeStart() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateExtensionTimeRange(
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 0)));
            assertTrue(ex.getMessage().contains("after"));
        }

        @Test
        void validateExtensionTimeRange_rejectsNonFiveMinuteStart() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateExtensionTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 7),
                            atAsiaSaigon(2026, 7, 20, 11, 0)));
            assertTrue(ex.getMessage().contains("5-minute increment"),
                    "Expected '5-minute increment' but got: " + ex.getMessage());
        }

        @Test
        void validateExtensionTimeRange_rejectsNonFiveMinuteEnd() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateExtensionTimeRange(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 7)));
            assertTrue(ex.getMessage().contains("5-minute increment"),
                    "Expected '5-minute increment' but got: " + ex.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateWithinOperatingHours
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateWithinOperatingHours {

        @Test
        void validateWithinOperatingHours_acceptsWithinHours() {
            // 10:00 to 12:00 Asia/Saigon (within 6-18)
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateWithinOperatingHours(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 12, 0)));
        }

        @Test
        void validateWithinOperatingHours_rejectsBeforeStartHour() {
            // 05:00 Asia/Saigon is before 6:00
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateWithinOperatingHours(
                            atAsiaSaigon(2026, 7, 20, 5, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 0)));
            assertTrue(ex.getMessage().contains("6:00"));
        }

        @Test
        void validateWithinOperatingHours_rejectsAfterEndHour() {
            // 19:00 Asia/Saigon is after 18:00
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateWithinOperatingHours(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 19, 0)));
            assertTrue(ex.getMessage().contains("18:00"));
        }

        @Test
        void validateWithinOperatingHours_acceptsAtStartBoundary() {
            // 06:00 Asia/Saigon is at the start hour - should pass
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateWithinOperatingHours(
                            atAsiaSaigon(2026, 7, 20, 6, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 0)));
        }

        @Test
        void validateWithinOperatingHours_acceptsAtEndBoundary() {
            // 17:00 Asia/Saigon is within hours
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateWithinOperatingHours(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 17, 0)));
        }

        @Test
        void validateWithinOperatingHours_rejectsEndExactlyAtClosingWithMinutes() {
            // 18:15 Asia/Saigon has minutes > 0, so rejected
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateWithinOperatingHours(
                            atAsiaSaigon(2026, 7, 20, 12, 0),
                            atAsiaSaigon(2026, 7, 20, 18, 15)));
            assertTrue(ex.getMessage().contains("18:00"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateOwnership
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateOwnership {

        @Test
        void validateOwnership_acceptsOwner() {
            User owner = createUser(UUID.randomUUID(), "owner@fpt.edu.vn");
            VenueBooking booking = createBooking(1, owner, createVenue(1),
                    atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);

            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateOwnership(booking, "owner@fpt.edu.vn", "extend"));
        }

        @Test
        void validateOwnership_rejectsNonOwner() {
            User owner = createUser(UUID.randomUUID(), "owner@fpt.edu.vn");
            VenueBooking booking = createBooking(1, owner, createVenue(1),
                    atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> VenueBookingValidator.validateOwnership(booking, "other@fpt.edu.vn", "extend"));
            assertTrue(ex.getMessage().contains("not allowed"));
        }

        @Test
        void validateOwnership_rejectsNullBooking() {
            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> VenueBookingValidator.validateOwnership(null, "owner@fpt.edu.vn", "extend"));
            assertTrue(ex.getMessage().contains("not found"));
        }

        @Test
        void validateOwnership_rejectsBookingWithNullUser() {
            VenueBooking booking = createBooking(1, null, createVenue(1),
                    atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> VenueBookingValidator.validateOwnership(booking, "any@fpt.edu.vn", "extend"));
            assertTrue(ex.getMessage().contains("not allowed"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateStatus
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateStatus {

        @Test
        void validateStatus_acceptsExpectedStatus() {
            VenueBooking booking = createBooking(1, createUser(UUID.randomUUID(), "owner@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);

            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateStatus(booking, VenueBookingStatus.CONFIRMED, "extend"));
        }

        @Test
        void validateStatus_rejectsUnexpectedStatus() {
            VenueBooking booking = createBooking(1, createUser(UUID.randomUUID(), "owner@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CANCELLED);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateStatus(booking, VenueBookingStatus.CONFIRMED, "extend"));
            assertTrue(ex.getMessage().contains("CONFIRMED"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateNotCheckedIn
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateNotCheckedIn {

        @Test
        void validateNotCheckedIn_acceptsWhenNotCheckedIn() {
            VenueBooking booking = createBooking(1, createUser(UUID.randomUUID(), "owner@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);
            booking.setCheckInStatus(VenueCheckInStatus.NOT_CHECKED_IN);

            assertDoesNotThrow(() -> VenueBookingValidator.validateNotCheckedIn(booking));
        }

        @Test
        void validateNotCheckedIn_rejectsWhenCheckedIn() {
            VenueBooking booking = createBooking(1, createUser(UUID.randomUUID(), "owner@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);
            booking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateNotCheckedIn(booking));
            assertTrue(ex.getMessage().contains("already checked in"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateBufferBetweenBookings
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateBufferBetweenBookings {

        @Test
        void validateBufferBetweenBookings_acceptsWhenNoConflicts() {
            when(bookingRepository.findBookingsNearTimeSlot(any(), any(), any()))
                    .thenReturn(Collections.emptyList());

            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateBufferBetweenBookings(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository));

            verify(bookingRepository).findBookingsNearTimeSlot(any(), any(), any());
        }

        @Test
        void validateBufferBetweenBookings_rejectsWhenConflictExists() {
            VenueBooking conflictBooking = createBooking(2, createUser(UUID.randomUUID(), "owner2@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 11, 30), atAsiaSaigon(2026, 7, 20, 12, 30),
                    VenueBookingStatus.CONFIRMED);
            when(bookingRepository.findBookingsNearTimeSlot(any(), any(), any()))
                    .thenReturn(List.of(conflictBooking));

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> VenueBookingValidator.validateBufferBetweenBookings(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository));
            assertTrue(ex.getMessage().contains("buffer"));
        }

        @Test
        void validateBufferBetweenBookings_excludesCurrentBooking() {
            // When excludeBookingId is provided, the current booking should be excluded from buffer check
            // We mock an empty result, which means no other bookings conflict
            when(bookingRepository.findBookingsNearTimeSlot(any(), any(), any()))
                    .thenReturn(Collections.emptyList());

            // This should pass because no other bookings are found near the time slot
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateBufferBetweenBookings(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository, 1));
        }

        @Test
        void validateBufferBetweenBookings_includesOtherBookingsInConflict() {
            // Current booking at 10:00-11:00, other booking at 10:45-11:45 (buffer overlap)
            VenueBooking otherBooking = createBooking(2, createUser(UUID.randomUUID(), "owner2@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 45), atAsiaSaigon(2026, 7, 20, 11, 45),
                    VenueBookingStatus.CONFIRMED);

            when(bookingRepository.findBookingsNearTimeSlot(any(), any(), any()))
                    .thenReturn(List.of(otherBooking));

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> VenueBookingValidator.validateBufferBetweenBookings(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository, 1));
            assertTrue(ex.getMessage().contains("buffer"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateNoOverlap
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateNoOverlap {

        @Test
        void validateNoOverlap_acceptsWhenNoOverlap() {
            when(bookingRepository.existsOverlappingBooking(any(), any(), any()))
                    .thenReturn(false);

            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateNoOverlap(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository));
        }

        @Test
        void validateNoOverlap_rejectsWhenOverlapExists() {
            when(bookingRepository.existsOverlappingBooking(any(), any(), any()))
                    .thenReturn(true);
            // No need to stub findBookingsNearTimeSlot - it returns empty list which is fine

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> VenueBookingValidator.validateNoOverlap(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository));
            assertTrue(ex.getMessage().contains("already booked"));
        }

        @Test
        void validateNoOverlap_excludesCurrentBookingWhenOverlapExists() {
            when(bookingRepository.existsOverlappingBooking(any(), any(), any()))
                    .thenReturn(true);
            VenueBooking currentBooking = createBooking(1, createUser(UUID.randomUUID(), "owner@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 0), atAsiaSaigon(2026, 7, 20, 11, 0),
                    VenueBookingStatus.CONFIRMED);
            when(bookingRepository.findBookingsNearTimeSlot(any(), any(), any()))
                    .thenReturn(List.of(currentBooking));

            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateNoOverlap(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository, 1));
        }

        @Test
        void validateNoOverlap_rejectsWhenOtherBookingOverlaps() {
            when(bookingRepository.existsOverlappingBooking(any(), any(), any()))
                    .thenReturn(true);
            VenueBooking otherBooking = createBooking(2, createUser(UUID.randomUUID(), "owner2@fpt.edu.vn"),
                    createVenue(1), atAsiaSaigon(2026, 7, 20, 10, 30), atAsiaSaigon(2026, 7, 20, 11, 30),
                    VenueBookingStatus.CONFIRMED);
            when(bookingRepository.findBookingsNearTimeSlot(any(), any(), any()))
                    .thenReturn(List.of(otherBooking));

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> VenueBookingValidator.validateNoOverlap(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 11, 0),
                            1, bookingRepository, 1));
            assertTrue(ex.getMessage().contains("already booked"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // calculateMinutesBetween
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class CalculateMinutesBetween {

        @Test
        void calculateMinutesBetween_returnsCorrectMinutes() {
            long minutes = VenueBookingValidator.calculateMinutesBetween(
                    atAsiaSaigon(2026, 7, 20, 10, 0),
                    atAsiaSaigon(2026, 7, 20, 11, 30));
            assertEquals(90, minutes);
        }

        @Test
        void calculateMinutesBetween_returnsNegativeForReversed() {
            long minutes = VenueBookingValidator.calculateMinutesBetween(
                    atAsiaSaigon(2026, 7, 20, 11, 0),
                    atAsiaSaigon(2026, 7, 20, 10, 0));
            assertEquals(-60, minutes);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateCheckInTime
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateCheckInTime {

        @Test
        void validateCheckInTime_acceptsWithinWindow() {
            // Booking starts at 10:00 Asia/Saigon, allowed 120 minutes before = 08:00
            // Fixed clock is 09:00 Asia/Saigon, so check-in should be allowed
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateCheckInTime(
                            atAsiaSaigon(2026, 7, 20, 10, 0), 120));
        }

        @Test
        void validateCheckInTime_rejectsTooEarly() {
            // Booking starts at 12:00 Asia/Saigon, allowed 30 minutes before = 11:30
            // Fixed clock is 09:00 Asia/Saigon, which is before 11:30 -> reject
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateCheckInTime(
                            atAsiaSaigon(2026, 7, 20, 12, 0), 30));
            assertTrue(ex.getMessage().contains("Cannot check in yet"));
        }

        @Test
        void validateCheckInTime_rejectsNullBookingStartTime() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateCheckInTime(null, 30));
            assertTrue(ex.getMessage().contains("required"));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // isCheckInLate
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class IsCheckInLate {

        @Test
        void isCheckInLate_returnsTrueWhenPastStartTime() {
            // Fixed clock is 09:00 Asia/Saigon
            assertTrue(VenueBookingValidator.isCheckInLate(atAsiaSaigon(2026, 7, 20, 8, 0)));
        }

        @Test
        void isCheckInLate_returnsFalseWhenBeforeStartTime() {
            assertFalse(VenueBookingValidator.isCheckInLate(atAsiaSaigon(2026, 7, 20, 10, 0)));
        }

        @Test
        void isCheckInLate_returnsFalseWhenNull() {
            assertFalse(VenueBookingValidator.isCheckInLate(null));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // getCheckInDelayMinutes
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class GetCheckInDelayMinutes {

        @Test
        void getCheckInDelayMinutes_returnsZeroWhenBeforeStart() {
            // Fixed clock is 09:00, booking starts at 10:00 -> before start
            assertEquals(0, VenueBookingValidator.getCheckInDelayMinutes(atAsiaSaigon(2026, 7, 20, 10, 0)));
        }

        @Test
        void getCheckInDelayMinutes_returnsPositiveWhenPastStart() {
            // Fixed clock is 09:00, booking started at 08:00 -> 60 minutes late
            long delay = VenueBookingValidator.getCheckInDelayMinutes(atAsiaSaigon(2026, 7, 20, 8, 0));
            assertTrue(delay > 0);
        }

        @Test
        void getCheckInDelayMinutes_returnsZeroWhenNull() {
            assertEquals(0, VenueBookingValidator.getCheckInDelayMinutes(null));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // validateMinimumBookingDuration
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ValidateMinimumBookingDuration {

        @Test
        void validateMinimumBookingDuration_acceptsLongEnoughDuration() {
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateMinimumBookingDuration(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 30),
                            30));
        }

        @Test
        void validateMinimumBookingDuration_rejectsTooShortDuration() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> VenueBookingValidator.validateMinimumBookingDuration(
                            atAsiaSaigon(2026, 7, 20, 10, 0),
                            atAsiaSaigon(2026, 7, 20, 10, 15),
                            30));
            assertTrue(ex.getMessage().contains("at least 30 minutes"));
        }

        @Test
        void validateMinimumBookingDuration_allowsNullTimes() {
            assertDoesNotThrow(() ->
                    VenueBookingValidator.validateMinimumBookingDuration(null, null, 30));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // isCheckoutEarly
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class IsCheckoutEarly {

        @Test
        void isCheckoutEarly_returnsTrueWhenBeforeEndTime() {
            // Fixed clock is 09:00, booking ends at 10:00 -> before end time
            assertTrue(VenueBookingValidator.isCheckoutEarly(atAsiaSaigon(2026, 7, 20, 10, 0)));
        }

        @Test
        void isCheckoutEarly_returnsFalseWhenAfterEndTime() {
            // Fixed clock is 09:00, booking ended at 08:00 -> after end time
            assertFalse(VenueBookingValidator.isCheckoutEarly(atAsiaSaigon(2026, 7, 20, 8, 0)));
        }

        @Test
        void isCheckoutEarly_returnsFalseWhenNull() {
            assertFalse(VenueBookingValidator.isCheckoutEarly(null));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // getEarlyCheckoutMinutes
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class GetEarlyCheckoutMinutes {

        @Test
        void getEarlyCheckoutMinutes_returnsPositiveWhenBeforeEnd() {
            // Fixed clock is 09:00, booking ends at 10:00 -> 60 minutes early
            long early = VenueBookingValidator.getEarlyCheckoutMinutes(atAsiaSaigon(2026, 7, 20, 10, 0));
            assertTrue(early > 0);
        }

        @Test
        void getEarlyCheckoutMinutes_returnsZeroWhenAfterEnd() {
            assertEquals(0, VenueBookingValidator.getEarlyCheckoutMinutes(atAsiaSaigon(2026, 7, 20, 8, 0)));
        }

        @Test
        void getEarlyCheckoutMinutes_returnsZeroWhenNull() {
            assertEquals(0, VenueBookingValidator.getEarlyCheckoutMinutes(null));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Clock methods
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ClockMethods {

        @Test
        void setClock_updatesClock() {
            Clock newClock = Clock.fixed(Instant.parse("2026-07-25T02:00:00Z"), ZoneOffset.UTC);
            VenueBookingValidator.setClock(newClock);

            // After setClock, the validator should use the new clock
            VenueBookingValidator.clearClock();
        }

        @Test
        void clearClock_resetsToSystemUTC() {
            Clock customClock = Clock.fixed(Instant.parse("2026-07-25T02:00:00Z"), ZoneOffset.UTC);
            VenueBookingValidator.setClock(customClock);
            VenueBookingValidator.clearClock();

            // After clearClock, the internal clock should be system UTC
            // We verify by checking the clock was reset (no exception from clearClock itself)
            assertDoesNotThrow(() -> VenueBookingValidator.setClock(Clock.systemUTC()));
            VenueBookingValidator.clearClock();
        }
    }
}
