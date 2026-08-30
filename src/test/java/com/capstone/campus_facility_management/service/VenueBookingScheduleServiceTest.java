package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.implement.VenueBookingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-level sanity test for the calendar schedule methods added for FE ticket 2026-07-24.
 *
 * <p>Verifies:
 * <ul>
 *   <li>Per-venue schedule passes filter collection to the repo unchanged.</li>
 *   <li>Global sessions method exists, accepts empty collection (returns all), and
 *       validates the {@code to > from} invariant.</li>
 *   <li>Missing venue surfaces a {@link com.capstone.campus_facility_management.exception.ResourceNotFoundException}
 *       rather than an empty list (FE expects 404 for unknown venue).</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class VenueBookingScheduleServiceTest {

    @Mock private VenueBookingRepository venueBookingRepository;
    @Mock private VenueRepository venueRepository;
    @Mock private com.capstone.campus_facility_management.repository.UserRepository userRepository;
    @Mock private com.capstone.campus_facility_management.service.UserBlacklistService blacklistService;
    @Mock private com.capstone.campus_facility_management.service.BookingExtensionService extensionService;
    @Mock private com.capstone.campus_facility_management.service.EmailService emailService;
    @Mock private com.capstone.campus_facility_management.service.VenueInAppNotificationService venueInAppNotificationService;
    @Mock private com.capstone.campus_facility_management.config.VenueBookingProperties venueBookingProperties;

    private VenueBookingServiceImpl service;
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-28T00:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        service = new VenueBookingServiceImpl(
                venueBookingRepository,
                venueRepository,
                userRepository,
                blacklistService,
                extensionService,
                emailService,
                venueInAppNotificationService,
                venueBookingProperties,
                clock
        );
    }

    private VenueBooking bookingEntity() {
        Venue venue = new Venue();
        venue.setId(1);
        venue.setName("Room A1-301");
        VenueBooking b = new VenueBooking();
        b.setId(100);
        b.setVenue(venue);
        b.setStartTime(Instant.parse("2026-08-01T08:00:00Z"));
        b.setEndTime(Instant.parse("2026-08-01T10:00:00Z"));
        b.setStatus(VenueBookingStatus.CONFIRMED);
        b.setEventName("Test event");
        return b;
    }

    @Test
    void perVenueSchedule_passesFilterCollectionToRepo() {
        Instant from = Instant.parse("2026-08-01T00:00:00Z");
        Instant to = Instant.parse("2026-08-31T23:59:59Z");
        EnumSet<VenueBookingStatus> filter = EnumSet.of(
                VenueBookingStatus.CONFIRMED, VenueBookingStatus.CANCELLED);

        when(venueRepository.existsById(1)).thenReturn(true);
        when(venueBookingRepository.findVenueScheduleByStatuses(eq(1), eq(from), eq(to), eq(filter)))
                .thenReturn(List.of(bookingEntity()));

        List<VenueBookingResponse> result = service.getVenueScheduleByStatuses(1, from, to, filter);

        assertNotNull(result);
        assertEquals(1, result.size());
        verify(venueBookingRepository)
                .findVenueScheduleByStatuses(eq(1), eq(from), eq(to), eq(filter));
        verify(venueBookingRepository, never()).findVenueScheduleAllStatuses(any(), any(), any());
    }

    @Test
    void perVenueSchedule_treatsNullStatusesAsEmptyAndDispatchesToAllStatuses() {
        Instant from = Instant.parse("2026-08-01T00:00:00Z");
        Instant to = Instant.parse("2026-08-31T23:59:59Z");

        when(venueRepository.existsById(1)).thenReturn(true);
        when(venueBookingRepository.findVenueScheduleAllStatuses(eq(1), eq(from), eq(to)))
                .thenReturn(List.of(bookingEntity()));

        // No NPE → null collection was normalised to empty list before reaching repo
        List<VenueBookingResponse> result = service.getVenueScheduleByStatuses(1, from, to, null);
        assertEquals(1, result.size());
        verify(venueBookingRepository).findVenueScheduleAllStatuses(eq(1), eq(from), eq(to));
        verify(venueBookingRepository, never()).findVenueScheduleByStatuses(any(), any(), any(), any());
    }

    @Test
    void perVenueSchedule_emptyStatuses_dispatchesToAllStatuses() {
        Instant from = Instant.parse("2026-08-01T00:00:00Z");
        Instant to = Instant.parse("2026-08-31T23:59:59Z");

        when(venueRepository.existsById(1)).thenReturn(true);
        when(venueBookingRepository.findVenueScheduleAllStatuses(eq(1), eq(from), eq(to)))
                .thenReturn(List.of(bookingEntity()));

        List<VenueBookingResponse> result = service.getVenueScheduleByStatuses(1, from, to, Collections.emptyList());
        assertEquals(1, result.size());
        verify(venueBookingRepository).findVenueScheduleAllStatuses(eq(1), eq(from), eq(to));
    }

    @Test
    void perVenueSchedule_throwsNotFoundForUnknownVenue() {
        Instant from = Instant.parse("2026-08-01T00:00:00Z");
        Instant to = Instant.parse("2026-08-31T23:59:59Z");
        when(venueRepository.existsById(99)).thenReturn(false);

        assertThrows(
                com.capstone.campus_facility_management.exception.ResourceNotFoundException.class,
                () -> service.getVenueScheduleByStatuses(99, from, to, null)
        );
        // Repository must NOT be queried when venue is missing
        verify(venueBookingRepository, never()).findVenueScheduleByStatuses(any(), any(), any(), any());
        verify(venueBookingRepository, never()).findVenueScheduleAllStatuses(any(), any(), any());
    }

    @Test
    void perVenueSchedule_rejectsInvertedTimeRange() {
        Instant from = Instant.parse("2026-08-31T00:00:00Z");
        Instant to = Instant.parse("2026-08-01T00:00:00Z");

        assertThrows(
                com.capstone.campus_facility_management.exception.BadRequestException.class,
                () -> service.getVenueScheduleByStatuses(1, from, to, null)
        );
    }

    @Test
    void globalSessions_acceptsEmptyStatusesAndDispatchesToAllStatuses() {
        Instant from = Instant.parse("2026-08-01T00:00:00Z");
        Instant to = Instant.parse("2026-08-31T23:59:59Z");

        when(venueBookingRepository.findSessionsAllStatuses(eq(from), eq(to)))
                .thenReturn(List.of(bookingEntity()));

        List<VenueBookingResponse> result = service.getSessionsInRange(from, to, null);
        assertEquals(1, result.size());
        verify(venueBookingRepository).findSessionsAllStatuses(eq(from), eq(to));
        verify(venueBookingRepository, never()).findSessionsByStatuses(any(), any(), any());
    }

    @Test
    void globalSessions_withNonEmptyStatuses_dispatchesToByStatuses() {
        Instant from = Instant.parse("2026-08-01T00:00:00Z");
        Instant to = Instant.parse("2026-08-31T23:59:59Z");
        EnumSet<VenueBookingStatus> filter = EnumSet.of(VenueBookingStatus.CONFIRMED);

        when(venueBookingRepository.findSessionsByStatuses(eq(from), eq(to), eq(filter)))
                .thenReturn(List.of(bookingEntity()));

        List<VenueBookingResponse> result = service.getSessionsInRange(from, to, filter);
        assertEquals(1, result.size());
        verify(venueBookingRepository).findSessionsByStatuses(eq(from), eq(to), eq(filter));
    }

    @Test
    void globalSessions_rejectsInvertedTimeRange() {
        Instant from = Instant.parse("2026-08-31T00:00:00Z");
        Instant to = Instant.parse("2026-08-01T00:00:00Z");

        assertThrows(
                com.capstone.campus_facility_management.exception.BadRequestException.class,
                () -> service.getSessionsInRange(from, to, null)
        );
    }
}
