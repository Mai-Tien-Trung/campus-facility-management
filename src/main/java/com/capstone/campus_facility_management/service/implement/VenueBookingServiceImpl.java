package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.VenueBookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class VenueBookingServiceImpl implements VenueBookingService {

    private final VenueBookingRepository venueBookingRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public VenueBookingResponse createBooking(String email, VenueBookingCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Booking request is required");
        }
        if (request.getVenueId() == null) {
            throw new BadRequestException("Venue id is required");
        }
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BadRequestException("Start time and end time are required");
        }

        Instant now = Instant.now();
        if (request.getStartTime().isBefore(now)) {
            throw new BadRequestException("Booking start time cannot be in the past");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BadRequestException("End time must be after start time");
        }

        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + request.getVenueId()));

        if (venue.getStatus() != VenueStatus.ACTIVE) {
            throw new BadRequestException("Venue is not available for booking");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        boolean hasConflict = venueBookingRepository.existsOverlappingBooking(
                venue.getId(),
                request.getStartTime(),
                request.getEndTime()
        );

        if (hasConflict) {
            throw new ConflictException("Venue is already booked for the selected time");
        }

        VenueBooking booking = VenueBooking.builder()
                .venue(venue)
                .user(user)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .build();

        VenueBooking saved = venueBookingRepository.save(booking);

        return VenueBookingResponse.builder()
                .id(saved.getId())
                .venueId(saved.getVenue().getId())
                .venueName(saved.getVenue().getName())
                .email(saved.getUser().getEmail())
                .startTime(saved.getStartTime())
                .endTime(saved.getEndTime())
                .status(saved.getStatus())
                .checkInStatus(saved.getCheckInStatus())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Override
    public List<VenueBookingResponse> getActiveBookings() {
        Instant now = Instant.now();

        return venueBookingRepository.findActiveBookings(now).stream()
                .map(saved -> VenueBookingResponse.builder()
                        .id(saved.getId())
                        .venueId(saved.getVenue().getId())
                        .venueName(saved.getVenue().getName())
                        .email(saved.getUser().getEmail())
                        .startTime(saved.getStartTime())
                        .endTime(saved.getEndTime())
                        .status(saved.getStatus())
                        .checkInStatus(saved.getCheckInStatus())
                        .createdAt(saved.getCreatedAt())
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public VenueBookingResponse checkoutBooking(String email, Integer bookingId) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }

        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + bookingId));

        // Ensure caller is the owner of the booking
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("You are not allowed to checkout this booking");
        }

        // Booking must be in CONFIRMED state to checkout
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be checked out");
        }

        // Mark as completed and set check-in status to CHECKED_IN (if not already)
        booking.setStatus(VenueBookingStatus.COMPLETED);
        if (booking.getCheckInStatus() == null || booking.getCheckInStatus() == VenueCheckInStatus.NOT_CHECKED_IN) {
            booking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
        }

        VenueBooking saved = venueBookingRepository.save(booking);

        return VenueBookingResponse.builder()
                .id(saved.getId())
                .venueId(saved.getVenue().getId())
                .venueName(saved.getVenue().getName())
                .email(saved.getUser().getEmail())
                .startTime(saved.getStartTime())
                .endTime(saved.getEndTime())
                .status(saved.getStatus())
                .checkInStatus(saved.getCheckInStatus())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Override
    public List<VenueBookingResponse> getAllBookingSessions() {
        return venueBookingRepository.findAllBookings().stream()
                .map(booking -> VenueBookingResponse.builder()
                        .id(booking.getId())
                        .venueId(booking.getVenue().getId())
                        .venueName(booking.getVenue().getName())
                        .email(booking.getUser().getEmail())
                        .startTime(booking.getStartTime())
                        .endTime(booking.getEndTime())
                        .status(booking.getStatus())
                        .checkInStatus(booking.getCheckInStatus())
                        .createdAt(booking.getCreatedAt())
                        .build())
                .toList();
    }
}