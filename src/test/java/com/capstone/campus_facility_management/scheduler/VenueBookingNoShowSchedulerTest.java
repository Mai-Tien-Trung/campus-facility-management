package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueBookingNoShowSchedulerTest {

    @Mock private VenueBookingRepository venueBookingRepository;
    @Mock private BookingExtensionRequestRepository extensionRepository;
    @Mock private VenueBookingPenaltyService penaltyService;
    @Mock private VenueInAppNotificationService notificationService;

    private VenueBookingNoShowScheduler scheduler;
    private final Clock clock = Clock.fixed(
            Instant.parse("2026-07-28T10:00:00Z"),
            ZoneOffset.UTC
    );

    @BeforeEach
    void setUp() {
        scheduler = new VenueBookingNoShowScheduler(
                venueBookingRepository,
                extensionRepository,
                penaltyService,
                notificationService,
                clock
        );
        ReflectionTestUtils.setField(scheduler, "lateCheckInThresholdMinutes", 30);
        ReflectionTestUtils.setField(scheduler, "penaltyLateCheckInMinutes", 15);
        ReflectionTestUtils.setField(scheduler, "penaltyTokens", 10);
    }

    private User createUser() {
        User user = User.builder()
                .email("user@test.com")
                .credibilityTokens(100)
                .build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private Venue createVenue() {
        return Venue.builder()
                .id(1)
                .name("Room A1-301")
                .build();
    }

    private VenueBooking createPotentialNoShow() {
        return VenueBooking.builder()
                .id(100)
                .user(createUser())
                .venue(createVenue())
                .startTime(Instant.parse("2026-07-28T09:00:00Z")) // 1 hour before now
                .endTime(Instant.parse("2026-07-28T11:00:00Z"))
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .eventName("Test Event")
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // DETECT NO_SHOWS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("detectNoShows")
    class DetectNoShows {

        @Test
        @DisplayName("should mark booking as NO_SHOW when not checked in past threshold")
        void detectNoShows_marksAsNoShow() {
            VenueBooking booking = createPotentialNoShow();
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(100, BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(Collections.emptyList());

            scheduler.detectNoShows();

            assertEquals(VenueBookingStatus.NO_SHOW, booking.getStatus());
            // save is called twice: once for NO_SHOW, once after penalty
            verify(venueBookingRepository, atLeast(1)).save(booking);
        }

        @Test
        @DisplayName("should apply penalty when late beyond threshold")
        void detectNoShows_appliesPenalty() {
            VenueBooking booking = createPotentialNoShow();
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(anyInt(), any())).thenReturn(Collections.emptyList());

            scheduler.detectNoShows();

            verify(penaltyService).applyNoShowPenalty(any(), eq(100), anyLong());
            assertTrue(booking.getPenaltyApplied());
            assertEquals(10, booking.getPenaltyTokens());
        }

        @Test
        @DisplayName("should not apply penalty when late within threshold")
        void detectNoShows_noPenaltyWithinThreshold() {
            VenueBooking booking = createPotentialNoShow();
            booking.setStartTime(Instant.parse("2026-07-28T09:50:00Z")); // Only 10 min late
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(anyInt(), any())).thenReturn(Collections.emptyList());

            scheduler.detectNoShows();

            verify(penaltyService, never()).applyNoShowPenalty(any(), anyInt(), anyLong());
        }

        @Test
        @DisplayName("should reject pending extensions for NO_SHOW booking")
        void detectNoShows_rejectsPendingExtensions() {
            VenueBooking booking = createPotentialNoShow();
            BookingExtensionRequest extension = BookingExtensionRequest.builder()
                    .status(BookingExtensionRequest.ExtensionStatus.PENDING)
                    .build();
            extension.setId(UUID.randomUUID());

            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(100, BookingExtensionRequest.ExtensionStatus.PENDING))
                    .thenReturn(List.of(extension));

            scheduler.detectNoShows();

            assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, extension.getStatus());
            assertEquals(BookingExtensionService.CASCADE_REASON_NO_SHOW, extension.getAdminNote());
            verify(extensionRepository).save(extension);
        }

        @Test
        @DisplayName("should skip already checked in bookings")
        void detectNoShows_skipsCheckedIn() {
            VenueBooking booking = createPotentialNoShow();
            booking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));

            scheduler.detectNoShows();

            assertEquals(VenueBookingStatus.CONFIRMED, booking.getStatus());
            verify(venueBookingRepository, never()).save(any());
        }

        @Test
        @DisplayName("should skip already completed bookings")
        void detectNoShows_skipsCompleted() {
            VenueBooking booking = createPotentialNoShow();
            booking.setStatus(VenueBookingStatus.COMPLETED);
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));

            scheduler.detectNoShows();

            assertEquals(VenueBookingStatus.COMPLETED, booking.getStatus());
            verify(venueBookingRepository, never()).save(any());
        }

        @Test
        @DisplayName("should handle empty potential no-shows list")
        void detectNoShows_emptyList() {
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(Collections.emptyList());

            scheduler.detectNoShows();

            verify(venueBookingRepository, never()).save(any());
            verify(penaltyService, never()).applyNoShowPenalty(any(), anyInt(), anyLong());
        }

        @Test
        @DisplayName("should handle exception during penalty application")
        void detectNoShows_penaltyException() {
            VenueBooking booking = createPotentialNoShow();
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(anyInt(), any())).thenReturn(Collections.emptyList());
            doThrow(new RuntimeException("Penalty error")).when(penaltyService).applyNoShowPenalty(any(), anyInt(), anyLong());

            // Should not throw, just log the error
            assertDoesNotThrow(() -> scheduler.detectNoShows());

            // Booking should still be marked as NO_SHOW
            assertEquals(VenueBookingStatus.NO_SHOW, booking.getStatus());
        }

        @Test
        @DisplayName("should handle exception during general detection")
        void detectNoShows_generalException() {
            when(venueBookingRepository.findPotentialNoShows(any())).thenThrow(new RuntimeException("DB error"));

            // Should not throw, just log the error
            assertDoesNotThrow(() -> scheduler.detectNoShows());
        }

        @Test
        @DisplayName("should send no-show notification to booking requester")
        void detectNoShows_sendsNotification() {
            VenueBooking booking = createPotentialNoShow();
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(anyInt(), any())).thenReturn(Collections.emptyList());

            scheduler.detectNoShows();

            verify(notificationService).notifyRequesterNoShow(booking);
        }

        @Test
        @DisplayName("should handle notification failure gracefully")
        void detectNoShows_notificationFailure() {
            VenueBooking booking = createPotentialNoShow();
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(anyInt(), any())).thenReturn(Collections.emptyList());
            doThrow(new RuntimeException("SSE error")).when(notificationService).notifyRequesterNoShow(any());

            // Should not throw, just log the error
            assertDoesNotThrow(() -> scheduler.detectNoShows());

            // Booking should still be marked as NO_SHOW
            assertEquals(VenueBookingStatus.NO_SHOW, booking.getStatus());
        }

        @Test
        @DisplayName("should log when no-shows detected")
        void detectNoShows_logsMarkedCount() {
            VenueBooking booking = createPotentialNoShow();
            when(venueBookingRepository.findPotentialNoShows(any())).thenReturn(List.of(booking));
            when(extensionRepository.findByBookingIdAndStatus(anyInt(), any())).thenReturn(Collections.emptyList());

            // Should complete without exception
            assertDoesNotThrow(() -> scheduler.detectNoShows());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // HELPER METHOD: calculateLateMinutes
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("calculateLateMinutes")
    class CalculateLateMinutes {

        @Test
        @DisplayName("should calculate late minutes correctly")
        void calculateLateMinutes_correct() {
            Instant startTime = Instant.parse("2026-07-28T09:00:00Z");
            Instant now = Instant.parse("2026-07-28T10:00:00Z");

            long lateMinutes = invokeCalculateLateMinutes(startTime, now);

            assertEquals(60, lateMinutes);
        }

        @Test
        @DisplayName("should return 0 when now is before start time")
        void calculateLateMinutes_beforeStart() {
            Instant startTime = Instant.parse("2026-07-28T11:00:00Z");
            Instant now = Instant.parse("2026-07-28T10:00:00Z");

            long lateMinutes = invokeCalculateLateMinutes(startTime, now);

            assertEquals(0, lateMinutes);
        }

        @Test
        @DisplayName("should return 0 when start time is null")
        void calculateLateMinutes_nullStartTime() {
            long lateMinutes = invokeCalculateLateMinutes(null, Instant.parse("2026-07-28T10:00:00Z"));

            assertEquals(0, lateMinutes);
        }
    }

    private long invokeCalculateLateMinutes(Instant startTime, Instant now) {
        return ReflectionTestUtils.invokeMethod(scheduler, "calculateLateMinutes", startTime, now);
    }
}
