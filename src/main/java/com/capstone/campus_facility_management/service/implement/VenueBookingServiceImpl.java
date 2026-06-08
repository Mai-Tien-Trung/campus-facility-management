package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.entity.VenueImage;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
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

    // ─── BUSINESS RULES ────────────────────────────────────────────────────────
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

        // ─── BUSINESS RULE 1: Validate booking is within operating hours (6AM - 6PM) ───
        if (!VenueBookingValidator.isWithinOperatingHours(request.getStartTime(), request.getEndTime(), "Asia/Ho_Chi_Minh")) {
            throw new BadRequestException(
                    "Booking must be within operating hours (6:00 AM - 6:00 PM). " +
                            "Requested: " + request.getStartTime() + " to " + request.getEndTime()
            );
        }

        // ─── Check for overlapping bookings ───
        boolean hasConflict = venueBookingRepository.existsOverlappingBooking(
                venue.getId(),
                request.getStartTime(),
                request.getEndTime()
        );

        if (hasConflict) {
            throw new ConflictException("Venue is already booked for the selected time");
        }

        // ─── BUSINESS RULE 2: Validate buffer time (15+ minutes) between sessions ─── [debugging]
        List<VenueBooking> nearbyBookings = venueBookingRepository.findBookingsNearTimeSlot(
                venue.getId(),
                request.getStartTime().minusSeconds(20 * 60),
                request.getEndTime().plusSeconds(20 * 60)
        );

        for (VenueBooking booking : nearbyBookings) {
            // Check buffer BEFORE this booking (previous booking's end time to this booking's start time)
            if (booking.getEndTime().isBefore(request.getStartTime())) {
                long minutesBuffer = VenueBookingValidator.calculateMinutesBetween(booking.getEndTime(), request.getStartTime());
                if (minutesBuffer < VenueBookingValidator.getBufferTimeMinutes()) {
                    throw new ConflictException(
                            "Insufficient buffer time before booking. Minimum " +
                                    VenueBookingValidator.getBufferTimeMinutes() + " minutes required. " +
                                    "Available: " + minutesBuffer + " minutes."
                    );
                }
            }
            // Check buffer AFTER this booking (this booking's end time to next booking's start time)
            else if (booking.getStartTime().isAfter(request.getEndTime())) {
                long minutesBuffer = VenueBookingValidator.calculateMinutesBetween(request.getEndTime(), booking.getStartTime());
                if (minutesBuffer < VenueBookingValidator.getBufferTimeMinutes()) {
                    throw new ConflictException(
                            "Insufficient buffer time after booking. Minimum " +
                                    VenueBookingValidator.getBufferTimeMinutes() + " minutes required. " +
                                    "Available: " + minutesBuffer + " minutes."
                    );
                }
            }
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
        return toResponse(saved);
    }

    // ─── READ-ONLY methods cần @Transactional(readOnly = true) để giữ Hibernate
    // session mở khi mapper truy cập venue (LAZY) và venue.images (LAZY) ────────
    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getActiveBookings() {
        Instant now = Instant.now();
        return venueBookingRepository.findActiveBookings(now).stream()
                .map(this::toResponse)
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
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getAllBookingSessions() {
        return venueBookingRepository.findAllBookings().stream()
                .map(this::toResponse)
                .toList();
    }

    // ─── MAPPER ────────────────────────────────────────────────────────────────

    /**
     * Convert {@link VenueBooking} entity sang {@link VenueBookingResponse} DTO
     * kèm theo thông tin venue (location, capacity, image, description) để FE
     * hiển thị trực tiếp mà không cần gọi thêm {@code GET /venues/{id}}.
     *
     * <p>Lưu ý: gọi sau khi entity đã được load — {@code venue} và {@code user}
     * được fetch eager trong JPA mapping (VenueBooking.venue là EAGER theo
     * default của Spring Data JPA cho {@code @ManyToOne} không có
     * {@code FetchType.LAZY}).</p>
     */
    private VenueBookingResponse toResponse(VenueBooking booking) {
        Venue venue = booking.getVenue();
        String firstImageUrl = (venue != null && venue.getImages() != null && !venue.getImages().isEmpty())
                ? venue.getImages().get(0).getImageUrl()
                : null;

        return VenueBookingResponse.builder()
                .id(booking.getId())
                .venueId(venue != null ? venue.getId() : null)
                .venueName(venue != null ? venue.getName() : null)
                .email(booking.getUser() != null ? booking.getUser().getEmail() : null)
                .startTime(booking.getStartTime())
                .endTime(booking.getEndTime())
                .status(booking.getStatus())
                .checkInStatus(booking.getCheckInStatus())
                .createdAt(booking.getCreatedAt())
                // Venue info enrich
                .venueLocation(venue != null ? venue.getLocation() : null)
                .venueCapacity(venue != null ? venue.getCapacity() : null)
                .venueImageUrl(firstImageUrl)
                .venueDescription(venue != null ? venue.getDescription() : null)
                .build();
    }
}
