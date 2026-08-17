package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.response.venueDashboard.VenueDashboardResponse;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.VenueDashboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class VenueDashboardServiceImpl implements VenueDashboardService {

    private final VenueRepository venueRepository;
    private final VenueBookingRepository venueBookingRepository;
    
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Override
    @Transactional(readOnly = true)
    public VenueDashboardResponse getDashboardStatistics() {
        List<Venue> allVenues = venueRepository.findAll();
        List<Venue> activeVenues = allVenues.stream()
                .filter(v -> v.getStatus() == VenueStatus.ACTIVE)
                .toList();
        List<Venue> maintenanceVenues = allVenues.stream()
                .filter(v -> v.getStatus() == VenueStatus.MAINTENANCE)
                .toList();

        List<VenueBooking> allBookings = venueBookingRepository.findAllBookings();
        
        long confirmedBookings = allBookings.stream()
                .filter(b -> b.getStatus() == VenueBookingStatus.CONFIRMED)
                .count();
        long completedBookings = allBookings.stream()
                .filter(b -> b.getStatus() == VenueBookingStatus.COMPLETED)
                .count();
        long cancelledBookings = allBookings.stream()
                .filter(b -> b.getStatus() == VenueBookingStatus.CANCELLED)
                .count();
        long noShowBookings = allBookings.stream()
                .filter(b -> b.getStatus() == VenueBookingStatus.NO_SHOW)
                .count();

        Instant now = Instant.now();
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate weekStart = today.minusDays(7);
        LocalDate monthStart = today.withDayOfMonth(1);

        Instant todayStart = today.atStartOfDay(ZONE).toInstant();
        Instant weekStartInstant = weekStart.atStartOfDay(ZONE).toInstant();
        Instant monthStartInstant = monthStart.atStartOfDay(ZONE).toInstant();

        long bookingsToday = allBookings.stream()
                .filter(b -> b.getCreatedAt() != null && !b.getCreatedAt().isBefore(todayStart))
                .count();
        long bookingsThisWeek = allBookings.stream()
                .filter(b -> b.getCreatedAt() != null && !b.getCreatedAt().isBefore(weekStartInstant))
                .count();
        long bookingsThisMonth = allBookings.stream()
                .filter(b -> b.getCreatedAt() != null && !b.getCreatedAt().isBefore(monthStartInstant))
                .count();

        long daysInMonth = today.getDayOfMonth();
        double averageBookingsPerDay = daysInMonth > 0 ? (double) bookingsThisMonth / daysInMonth : 0;

        double utilizationRate = calculateUtilizationRate(allVenues, allBookings);

        return VenueDashboardResponse.builder()
                .totalVenues(allVenues.size())
                .activeVenues(activeVenues.size())
                .maintenanceVenues(maintenanceVenues.size())
                .totalBookings(allBookings.size())
                .confirmedBookings(confirmedBookings)
                .completedBookings(completedBookings)
                .cancelledBookings(cancelledBookings)
                .noShowBookings(noShowBookings)
                .bookingsToday(bookingsToday)
                .bookingsThisWeek(bookingsThisWeek)
                .bookingsThisMonth(bookingsThisMonth)
                .averageBookingsPerDay(Math.round(averageBookingsPerDay * 100.0) / 100.0)
                .utilizationRate(Math.round(utilizationRate * 100.0) / 100.0)
                .build();
    }

    private double calculateUtilizationRate(List<Venue> venues, List<VenueBooking> bookings) {
        if (venues.isEmpty()) {
            return 0.0;
        }

        Instant now = Instant.now();
        Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);

        long totalSlots = 0;
        long bookedSlots = 0;

        for (Venue venue : venues) {
            List<VenueBooking> venueBookings = bookings.stream()
                    .filter(b -> b.getVenue() != null && b.getVenue().getId().equals(venue.getId()))
                    .filter(b -> b.getStatus() == VenueBookingStatus.CONFIRMED || b.getStatus() == VenueBookingStatus.COMPLETED)
                    .filter(b -> b.getStartTime() != null && b.getStartTime().isAfter(thirtyDaysAgo))
                    .toList();

            for (VenueBooking booking : venueBookings) {
                long durationMinutes = ChronoUnit.MINUTES.between(booking.getStartTime(), booking.getEndTime());
                totalSlots += 30 * 24 * 60;
                bookedSlots += durationMinutes;
            }
        }

        if (totalSlots == 0) {
            return 0.0;
        }

        return (double) bookedSlots / totalSlots * 100;
    }
}
