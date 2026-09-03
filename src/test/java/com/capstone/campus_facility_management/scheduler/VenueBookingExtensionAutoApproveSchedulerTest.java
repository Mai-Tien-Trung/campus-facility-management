package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueBookingExtensionAutoApproveSchedulerTest {

    @Mock private BookingExtensionRequestRepository extensionRepository;
    @Mock private VenueBookingRepository bookingRepository;
    @Mock private VenueBookingProperties properties;
    @Mock private VenueInAppNotificationService notificationService;

    private VenueBookingExtensionAutoApproveScheduler scheduler;
    private final Clock clock = Clock.fixed(
            Instant.parse("2026-07-28T10:00:00Z"),
            ZoneOffset.UTC
    );

    @BeforeEach
    void setUp() {
        scheduler = new VenueBookingExtensionAutoApproveScheduler(
                extensionRepository,
                bookingRepository,
                properties,
                notificationService,
                clock
        );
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

    private VenueBooking createBooking() {
        return VenueBooking.builder()
                .id(100)
                .user(createUser())
                .venue(createVenue())
                .startTime(Instant.parse("2026-07-28T08:00:00Z"))
                .endTime(Instant.parse("2026-07-28T10:00:00Z"))
                .status(VenueBookingStatus.CONFIRMED)
                .build();
    }

    private BookingExtensionRequest createPendingExtension(VenueBooking booking, Instant newEndTime) {
        BookingExtensionRequest ext = BookingExtensionRequest.builder()
                .booking(booking)
                .user(booking.getUser())
                .originalEndTime(booking.getEndTime())
                .newEndTime(newEndTime.atOffset(ZoneOffset.UTC))
                .status(BookingExtensionRequest.ExtensionStatus.PENDING)
                .build();
        ext.setId(UUID.randomUUID());
        ext.setCreatedAt(OffsetDateTime.parse("2026-07-28T09:50:00Z"));
        return ext;
    }

    // ═══════════════════════════════════════════════════════════════════
    // AUTO APPROVE EXTENSIONS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("autoApproveExtensions")
    class AutoApproveExtensions {

        @Test
        @DisplayName("should auto-approve when no conflict")
        void autoApprove_noConflict_approvesExtension() {
            VenueBooking booking = createBooking();
            Instant newEndTime = Instant.parse("2026-07-28T12:00:00Z");
            BookingExtensionRequest ext = createPendingExtension(booking, newEndTime);

            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(List.of(ext));
            when(bookingRepository.existsOverlappingBooking(anyInt(), any(), any())).thenReturn(false);
            when(bookingRepository.findBookingsNearTimeSlot(anyInt(), any(), any())).thenReturn(Collections.emptyList());

            scheduler.autoApproveExtensions();

            assertEquals(BookingExtensionRequest.ExtensionStatus.APPROVED, ext.getStatus());
            assertEquals(newEndTime, booking.getEndTime());
            assertEquals(VenueBookingExtensionAutoApproveScheduler.REASON_AUTO_APPROVE, ext.getAdminNote());
            assertNotNull(ext.getDecidedAt());
            verify(bookingRepository).save(booking);
            verify(extensionRepository).save(ext);
            verify(notificationService).notifyRequesterExtensionDecision(ext, true);
        }

        @Test
        @DisplayName("should auto-reject when conflict exists")
        void autoApprove_conflict_rejectsExtension() {
            VenueBooking booking = createBooking();
            Instant newEndTime = Instant.parse("2026-07-28T12:00:00Z");
            BookingExtensionRequest ext = createPendingExtension(booking, newEndTime);

            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(List.of(ext));
            // existsOverlappingBooking trả true → ConflictException
            when(bookingRepository.existsOverlappingBooking(anyInt(), any(), any())).thenReturn(true);
            VenueBooking otherBooking = VenueBooking.builder().id(200).build();
            when(bookingRepository.findBookingsNearTimeSlot(anyInt(), any(), any()))
                    .thenReturn(List.of(otherBooking));

            scheduler.autoApproveExtensions();

            assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, ext.getStatus());
            assertEquals(VenueBookingExtensionAutoApproveScheduler.REASON_CONFLICT, ext.getAdminNote());
            verify(bookingRepository, never()).save(booking); // endTime không đổi
            verify(notificationService).notifyRequesterExtensionDecision(ext, false);
        }

        @Test
        @DisplayName("should skip when config is 0 (disabled)")
        void autoApprove_disabled_skips() {
            when(properties.getExtensionAutoApproveMinutes()).thenReturn(0);

            scheduler.autoApproveExtensions();

            verify(extensionRepository, never()).findPendingOlderThan(any(), any());
        }

        @Test
        @DisplayName("should skip when booking is no longer CONFIRMED")
        void autoApprove_bookingNotConfirmed_skips() {
            VenueBooking booking = createBooking();
            booking.setStatus(VenueBookingStatus.NO_SHOW);
            Instant newEndTime = Instant.parse("2026-07-28T12:00:00Z");
            BookingExtensionRequest ext = createPendingExtension(booking, newEndTime);

            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(List.of(ext));

            scheduler.autoApproveExtensions();

            assertEquals(BookingExtensionRequest.ExtensionStatus.PENDING, ext.getStatus());
            verify(bookingRepository, never()).save(any());
            verify(extensionRepository, never()).save(any());
        }

        @Test
        @DisplayName("should skip when newEndTime is in the past")
        void autoApprove_newEndTimePast_skips() {
            VenueBooking booking = createBooking();
            // newEndTime = 09:30 → đã qua (now = 10:00)
            Instant newEndTime = Instant.parse("2026-07-28T09:30:00Z");
            BookingExtensionRequest ext = createPendingExtension(booking, newEndTime);

            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(List.of(ext));

            scheduler.autoApproveExtensions();

            assertEquals(BookingExtensionRequest.ExtensionStatus.PENDING, ext.getStatus());
            verify(bookingRepository, never()).save(any());
        }

        @Test
        @DisplayName("should handle empty pending list")
        void autoApprove_emptyList() {
            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(Collections.emptyList());

            scheduler.autoApproveExtensions();

            verify(bookingRepository, never()).save(any());
            verify(extensionRepository, never()).save(any());
        }

        @Test
        @DisplayName("should handle notification failure gracefully")
        void autoApprove_notificationFailure() {
            VenueBooking booking = createBooking();
            Instant newEndTime = Instant.parse("2026-07-28T12:00:00Z");
            BookingExtensionRequest ext = createPendingExtension(booking, newEndTime);

            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(List.of(ext));
            when(bookingRepository.existsOverlappingBooking(anyInt(), any(), any())).thenReturn(false);
            when(bookingRepository.findBookingsNearTimeSlot(anyInt(), any(), any())).thenReturn(Collections.emptyList());
            doThrow(new RuntimeException("SSE error")).when(notificationService)
                    .notifyRequesterExtensionDecision(any(), anyBoolean());

            // Không nên throw — notification failure không crash scheduler
            assertDoesNotThrow(() -> scheduler.autoApproveExtensions());

            // Vẫn approve dù notification fail
            assertEquals(BookingExtensionRequest.ExtensionStatus.APPROVED, ext.getStatus());
            assertEquals(newEndTime, booking.getEndTime());
        }

        @Test
        @DisplayName("should handle general exception gracefully")
        void autoApprove_generalException() {
            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenThrow(new RuntimeException("DB error"));

            assertDoesNotThrow(() -> scheduler.autoApproveExtensions());
        }

        @Test
        @DisplayName("should log when auto-approve completes")
        void autoApprove_logsResult() {
            VenueBooking booking = createBooking();
            Instant newEndTime = Instant.parse("2026-07-28T12:00:00Z");
            BookingExtensionRequest ext = createPendingExtension(booking, newEndTime);

            when(properties.getExtensionAutoApproveMinutes()).thenReturn(5);
            when(extensionRepository.findPendingOlderThan(any(), any())).thenReturn(List.of(ext));
            when(bookingRepository.existsOverlappingBooking(anyInt(), any(), any())).thenReturn(false);
            when(bookingRepository.findBookingsNearTimeSlot(anyInt(), any(), any())).thenReturn(Collections.emptyList());

            assertDoesNotThrow(() -> scheduler.autoApproveExtensions());
        }
    }
}
