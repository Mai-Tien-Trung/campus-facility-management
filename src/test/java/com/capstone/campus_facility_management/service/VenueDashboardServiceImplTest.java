package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.response.venueDashboard.VenueDashboardResponse;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.implement.VenueDashboardServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueDashboardServiceImplTest {

    @Mock private VenueRepository venueRepository;
    @Mock private VenueBookingRepository venueBookingRepository;

    private VenueDashboardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VenueDashboardServiceImpl(venueRepository, venueBookingRepository);
    }

    private Venue createVenue(Integer id, VenueStatus status) {
        return Venue.builder()
                .id(id)
                .name("Venue " + id)
                .status(status)
                .build();
    }

    private VenueBooking createBooking(Integer id, Venue venue, VenueBookingStatus status, Instant createdAt) {
        return VenueBooking.builder()
                .id(id)
                .venue(venue)
                .startTime(Instant.now())
                .endTime(Instant.now().plusSeconds(3600))
                .status(status)
                .createdAt(createdAt)
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET DASHBOARD STATISTICS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getDashboardStatistics")
    class GetDashboardStatistics {

        @Test
        @DisplayName("should return correct statistics with bookings")
        void getDashboardStatistics_withBookings() {
            Venue activeVenue = createVenue(1, VenueStatus.ACTIVE);
            Venue maintenanceVenue = createVenue(2, VenueStatus.MAINTENANCE);
            Venue closeVenue = createVenue(3, VenueStatus.CLOSE);

            Instant now = Instant.now();
            Instant today = LocalDate.now().atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();

            VenueBooking confirmed = createBooking(1, activeVenue, VenueBookingStatus.CONFIRMED, now);
            VenueBooking completed = createBooking(2, activeVenue, VenueBookingStatus.COMPLETED, now);
            VenueBooking cancelled = createBooking(3, activeVenue, VenueBookingStatus.CANCELLED, now);
            VenueBooking noShow = createBooking(4, activeVenue, VenueBookingStatus.NO_SHOW, now);

            when(venueRepository.findAll()).thenReturn(List.of(activeVenue, maintenanceVenue, closeVenue));
            when(venueBookingRepository.findAllBookings()).thenReturn(List.of(confirmed, completed, cancelled, noShow));

            VenueDashboardResponse result = service.getDashboardStatistics();

            assertEquals(3, result.getTotalVenues());
            assertEquals(1, result.getActiveVenues());
            assertEquals(1, result.getMaintenanceVenues());
            assertEquals(4, result.getTotalBookings());
            assertEquals(1, result.getConfirmedBookings());
            assertEquals(1, result.getCompletedBookings());
            assertEquals(1, result.getCancelledBookings());
            assertEquals(1, result.getNoShowBookings());
            assertTrue(result.getBookingsToday() >= 1);
            assertTrue(result.getBookingsThisWeek() >= 1);
            assertTrue(result.getBookingsThisMonth() >= 1);
        }

        @Test
        @DisplayName("should return zero statistics when no data")
        void getDashboardStatistics_empty() {
            when(venueRepository.findAll()).thenReturn(List.of());
            when(venueBookingRepository.findAllBookings()).thenReturn(List.of());

            VenueDashboardResponse result = service.getDashboardStatistics();

            assertEquals(0, result.getTotalVenues());
            assertEquals(0, result.getActiveVenues());
            assertEquals(0, result.getMaintenanceVenues());
            assertEquals(0, result.getTotalBookings());
            assertEquals(0, result.getConfirmedBookings());
            assertEquals(0, result.getCompletedBookings());
            assertEquals(0, result.getCancelledBookings());
            assertEquals(0, result.getNoShowBookings());
            assertEquals(0, result.getBookingsToday());
            assertEquals(0, result.getBookingsThisWeek());
            assertEquals(0, result.getBookingsThisMonth());
        }

        @Test
        @DisplayName("should calculate correct utilization rate")
        void getDashboardStatistics_utilizationRate() {
            Venue venue1 = createVenue(1, VenueStatus.ACTIVE);
            Venue venue2 = createVenue(2, VenueStatus.ACTIVE);

            Instant now = Instant.now();
            Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);

            VenueBooking booking1 = VenueBooking.builder()
                    .id(1)
                    .venue(venue1)
                    .status(VenueBookingStatus.CONFIRMED)
                    .startTime(thirtyDaysAgo.plusSeconds(3600))
                    .endTime(thirtyDaysAgo.plusSeconds(7200)) // 2 hours
                    .createdAt(now)
                    .build();

            when(venueRepository.findAll()).thenReturn(List.of(venue1, venue2));
            when(venueBookingRepository.findAllBookings()).thenReturn(List.of(booking1));

            VenueDashboardResponse result = service.getDashboardStatistics();

            // Utilization = booked slots / (total slots)
            // Total slots = venues * 30 days * 24 hours * 60 minutes
            // Booked slots = 1 booking * 120 minutes
            assertTrue(result.getUtilizationRate() > 0);
            assertTrue(result.getUtilizationRate() <= 100);
        }

        @Test
        @DisplayName("should return zero utilization rate when no active venues")
        void getDashboardStatistics_zeroUtilizationNoVenues() {
            Venue archivedVenue = createVenue(1, VenueStatus.ARCHIVED);

            when(venueRepository.findAll()).thenReturn(List.of(archivedVenue));
            when(venueBookingRepository.findAllBookings()).thenReturn(List.of());

            VenueDashboardResponse result = service.getDashboardStatistics();

            assertEquals(0.0, result.getUtilizationRate());
        }

        @Test
        @DisplayName("should handle null createdAt in bookings")
        void getDashboardStatistics_nullCreatedAt() {
            Venue venue = createVenue(1, VenueStatus.ACTIVE);
            VenueBooking bookingWithNull = createBooking(1, venue, VenueBookingStatus.CONFIRMED, null);

            when(venueRepository.findAll()).thenReturn(List.of(venue));
            when(venueBookingRepository.findAllBookings()).thenReturn(List.of(bookingWithNull));

            VenueDashboardResponse result = service.getDashboardStatistics();

            assertEquals(1, result.getTotalBookings());
            assertEquals(0, result.getBookingsToday());
            assertEquals(0, result.getBookingsThisWeek());
            assertEquals(0, result.getBookingsThisMonth());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CALCULATE UTILIZATION RATE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("calculateUtilizationRate")
    class CalculateUtilizationRate {

        @Test
        @DisplayName("should return 0 for empty venues list")
        void calculateUtilizationRate_emptyVenues() {
            double rate = invokeCalculateUtilizationRate(List.of(), List.of());
            assertEquals(0.0, rate);
        }

        @Test
        @DisplayName("should calculate rate for venues with bookings")
        void calculateUtilizationRate_withBookings() {
            Venue venue = createVenue(1, VenueStatus.ACTIVE);
            Instant now = Instant.now();
            Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);

            VenueBooking booking = VenueBooking.builder()
                    .id(1)
                    .venue(venue)
                    .status(VenueBookingStatus.CONFIRMED)
                    .startTime(thirtyDaysAgo.plusSeconds(3600))
                    .endTime(thirtyDaysAgo.plusSeconds(5400)) // 30 min booking
                    .build();

            double rate = invokeCalculateUtilizationRate(List.of(venue), List.of(booking));

            assertTrue(rate > 0);
        }

        @Test
        @DisplayName("should only count CONFIRMED and COMPLETED bookings")
        void calculateUtilizationRate_onlyActiveStatuses() {
            Venue venue = createVenue(1, VenueStatus.ACTIVE);
            Instant now = Instant.now();
            Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);

            VenueBooking confirmedBooking = VenueBooking.builder()
                    .id(1)
                    .venue(venue)
                    .status(VenueBookingStatus.CONFIRMED)
                    .startTime(thirtyDaysAgo.plusSeconds(3600))
                    .endTime(thirtyDaysAgo.plusSeconds(7200))
                    .build();

            VenueBooking cancelledBooking = VenueBooking.builder()
                    .id(2)
                    .venue(venue)
                    .status(VenueBookingStatus.CANCELLED)
                    .startTime(thirtyDaysAgo.plusSeconds(3600))
                    .endTime(thirtyDaysAgo.plusSeconds(7200))
                    .build();

            VenueBooking noShowBooking = VenueBooking.builder()
                    .id(3)
                    .venue(venue)
                    .status(VenueBookingStatus.NO_SHOW)
                    .startTime(thirtyDaysAgo.plusSeconds(3600))
                    .endTime(thirtyDaysAgo.plusSeconds(7200))
                    .build();

            double confirmedRate = invokeCalculateUtilizationRate(List.of(venue), List.of(confirmedBooking));
            double withCancelledRate = invokeCalculateUtilizationRate(List.of(venue), List.of(confirmedBooking, cancelledBooking, noShowBooking));

            assertEquals(confirmedRate, withCancelledRate);
        }

        @Test
        @DisplayName("should handle null venue in bookings")
        void calculateUtilizationRate_nullVenue() {
            Venue venue = createVenue(1, VenueStatus.ACTIVE);
            VenueBooking bookingWithNullVenue = VenueBooking.builder()
                    .id(1)
                    .venue(null)
                    .status(VenueBookingStatus.CONFIRMED)
                    .startTime(Instant.now().minusSeconds(3600))
                    .endTime(Instant.now())
                    .build();

            // Should not throw
            double rate = invokeCalculateUtilizationRate(List.of(venue), List.of(bookingWithNullVenue));
            assertTrue(rate >= 0);
        }

        @Test
        @DisplayName("should handle null startTime in bookings")
        void calculateUtilizationRate_nullStartTime() {
            Venue venue = createVenue(1, VenueStatus.ACTIVE);
            VenueBooking booking = VenueBooking.builder()
                    .id(1)
                    .venue(venue)
                    .status(VenueBookingStatus.CONFIRMED)
                    .startTime(null)
                    .endTime(Instant.now())
                    .build();

            // Should not throw
            double rate = invokeCalculateUtilizationRate(List.of(venue), List.of(booking));
            assertTrue(rate >= 0);
        }
    }

    private double invokeCalculateUtilizationRate(List<Venue> venues, List<VenueBooking> bookings) {
        return org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                service, "calculateUtilizationRate", venues, bookings);
    }
}
