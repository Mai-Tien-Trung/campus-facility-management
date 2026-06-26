package com.capstone.campus_facility_management.utils.Validators;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public final class VenueBookingValidator {
    private VenueBookingValidator(){    }

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int OPERATING_START_HOUR = 6;
    private static final int OPERATING_END_HOUR = 18;
    private static final long BUFFER_TIME_MINUTES = 15;
    public static final long TIME_SLOT_INCREMENT_MINUTES = 15;


    public static void validateCreateRequest(VenueBookingCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Booking request is required");
        }
        if (request.getVenueId() == null) {
            throw new BadRequestException("Venue id is required");
        }
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BadRequestException("Start time and end time are required");
        }
        validateTimeRange(request.getStartTime(), request.getEndTime());
    }

    public static void validateUpdateRequest(VenueBookingUpdateRequest request) {
        if (request == null) {
            throw new BadRequestException("Booking request is required");
        }
    }

    public static void validateTimeRange(Instant startTime, Instant endTime) {
        if (startTime == null || endTime == null) {
            throw new BadRequestException("Start time and end time are required");
        }
        if (startTime.isBefore(Instant.now())) {
            throw new BadRequestException("Booking start time cannot be in the past");
        }
        if (!endTime.isAfter(startTime)) {
            throw new BadRequestException("End time must be after start time");
        }

        // Validate 15-minute time slot increments
        LocalDateTime startLocal = LocalDateTime.ofInstant(startTime, DEFAULT_ZONE);
        LocalDateTime endLocal = LocalDateTime.ofInstant(endTime, DEFAULT_ZONE);

        int startMinutes = startLocal.getMinute();
        int endMinutes = endLocal.getMinute();

        if (startMinutes % TIME_SLOT_INCREMENT_MINUTES != 0) {
            throw new BadRequestException(
                    "Booking start time must be on a 15-minute increment (00, 15, 30, 45). " +
                    "Current: " + startMinutes + " minutes"
            );
        }

        if (endMinutes % TIME_SLOT_INCREMENT_MINUTES != 0) {
            throw new BadRequestException(
                    "Booking end time must be on a 15-minute increment (00, 15, 30, 45). " +
                    "Current: " + endMinutes + " minutes"
            );
        }
    }

    public static void validateWithinOperatingHours(Instant startTime, Instant endTime) {
        LocalDateTime startLocal = LocalDateTime.ofInstant(startTime, DEFAULT_ZONE);
        LocalDateTime endLocal = LocalDateTime.ofInstant(endTime, DEFAULT_ZONE);

        if (startLocal.getHour() < OPERATING_START_HOUR) {
            throw new BadRequestException("Booking must start at or after 6:00 AM");
        }

        if (endLocal.getHour() > OPERATING_END_HOUR ||
                (endLocal.getHour() == OPERATING_END_HOUR && (endLocal.getMinute() > 0 || endLocal.getSecond() > 0))) {
            throw new BadRequestException("Booking must end at or before 6:00 PM");
        }
    }

    public static void validateOwnership(VenueBooking booking, String email, String action) {
        if (booking == null) {
            throw new ResourceNotFoundException("Venue booking not found");
        }
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new ConflictException("You are not allowed to " + action + " this booking");
        }
    }

    public static void validateStatus(VenueBooking booking, VenueBookingStatus expectedStatus, String action) {
        if (booking.getStatus() != expectedStatus) {
            throw new BadRequestException("Only " + expectedStatus + " bookings can be " + action);
        }
    }

    public static void validateNotCheckedIn(VenueBooking booking) {
        if (booking.getCheckInStatus() == VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException("Booking is already checked in");
        }
    }

    public static void validateBufferBetweenBookings(Instant startTime, Instant endTime, Integer venueId, VenueBookingRepository repository) {
        validateBufferBetweenBookings(startTime, endTime, venueId, repository, null);
    }

    public static void validateBufferBetweenBookings(Instant startTime, Instant endTime, Integer venueId, VenueBookingRepository repository, Integer excludeBookingId) {

        Instant startWithBuffer = startTime.minus(BUFFER_TIME_MINUTES, ChronoUnit.MINUTES);
        Instant endWithBuffer = endTime.plus(BUFFER_TIME_MINUTES, ChronoUnit.MINUTES);

        List<VenueBooking> conflictingBookings = repository.findBookingsNearTimeSlot(
                venueId,
                startWithBuffer,
                endWithBuffer
        );

        // Exclude the current booking if updating
        if (excludeBookingId != null) {
            conflictingBookings = conflictingBookings.stream()
                    .filter(b -> !b.getId().equals(excludeBookingId))
                    .toList();
        }

        if (!conflictingBookings.isEmpty()) {
            throw new ConflictException(
                    "Time slot overlaps with another booking or violates the minimum "
                            + BUFFER_TIME_MINUTES + "-minute buffer rule."
            );
        }
    }


    public static void validateNoOverlap(Instant startTime, Instant endTime, Integer venueId, VenueBookingRepository repository) {
        validateNoOverlap(startTime, endTime, venueId, repository, null);
    }

    public static void validateNoOverlap(Instant startTime, Instant endTime, Integer venueId, VenueBookingRepository repository, Integer excludeBookingId) {
        boolean hasConflict = repository.existsOverlappingBooking(
                venueId,
                startTime,
                endTime
        );

        if (hasConflict && excludeBookingId != null) {
            // Double-check: fetch the overlapping bookings and exclude current one
            List<VenueBooking> overlapping = repository.findBookingsNearTimeSlot(venueId, startTime, endTime);
            hasConflict = overlapping.stream()
                    .anyMatch(b -> !b.getId().equals(excludeBookingId));
        }

        if (hasConflict) {
            throw new ConflictException("Venue is already booked for the selected time");
        }
    }

    public static long calculateMinutesBetween(Instant time1, Instant time2) {
        return ChronoUnit.MINUTES.between(time1, time2);
    }

    public static long getBufferTimeMinutes() {
        return BUFFER_TIME_MINUTES;
    }

    public static int getOperatingStartHour() {
        return OPERATING_START_HOUR;
    }

    public static int getOperatingEndHour() {
        return OPERATING_END_HOUR;
    }

    /**
     * Validate that booking start time is within the allowed time before event start.
     * Users can check in up to this many minutes before the scheduled start time.
     */
    public static void validateCheckInTime(Instant bookingStartTime, int allowedMinutesBefore) {
        if (bookingStartTime == null) {
            throw new BadRequestException("Booking start time is required");
        }

        Instant now = Instant.now();
        Instant earliestCheckInTime = bookingStartTime.minus(allowedMinutesBefore, ChronoUnit.MINUTES);

        if (now.isBefore(earliestCheckInTime)) {
            throw new BadRequestException(
                    "Cannot check in yet. Check-in opens " + allowedMinutesBefore + " minutes before the scheduled start time."
            );
        }
    }

    /**
     * Check if check-in is late (after booking start time).
     */
    public static boolean isCheckInLate(Instant bookingStartTime) {
        if (bookingStartTime == null) {
            return false;
        }
        return Instant.now().isAfter(bookingStartTime);
    }

    /**
     * Calculate how many minutes late the check-in is.
     */
    public static long getCheckInDelayMinutes(Instant bookingStartTime) {
        if (bookingStartTime == null) {
            return 0;
        }
        Instant now = Instant.now();
        if (now.isBefore(bookingStartTime)) {
            return 0;
        }
        return ChronoUnit.MINUTES.between(bookingStartTime, now);
    }

    /**
     * Validate that checkout is not too early (should be after a minimum duration).
     * Default minimum booking duration is 30 minutes.
     */
    public static void validateMinimumBookingDuration(Instant startTime, Instant endTime, int minimumMinutes) {
        if (startTime == null || endTime == null) {
            return;
        }
        long durationMinutes = ChronoUnit.MINUTES.between(startTime, endTime);
        if (durationMinutes < minimumMinutes) {
            throw new BadRequestException(
                    "Booking duration must be at least " + minimumMinutes + " minutes"
            );
        }
    }

    /**
     * Check if checkout is early compared to the scheduled end time.
     */
    public static boolean isCheckoutEarly(Instant bookingEndTime) {
        if (bookingEndTime == null) {
            return false;
        }
        return Instant.now().isBefore(bookingEndTime);
    }

    /**
     * Calculate how many minutes early the checkout is.
     */
    public static long getEarlyCheckoutMinutes(Instant bookingEndTime) {
        if (bookingEndTime == null) {
            return 0;
        }
        Instant now = Instant.now();
        if (now.isAfter(bookingEndTime)) {
            return 0;
        }
        return ChronoUnit.MINUTES.between(now, bookingEndTime);
    }
}