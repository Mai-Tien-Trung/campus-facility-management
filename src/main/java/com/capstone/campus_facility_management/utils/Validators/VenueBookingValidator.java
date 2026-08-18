package com.capstone.campus_facility_management.utils.Validators;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public final class VenueBookingValidator {
    private VenueBookingValidator(){    }

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static VenueBookingProperties properties;

    /**
     * Mutable clock so unit tests can pin "now" to a deterministic instant
     * without rewriting the public API of every validator method. Production
     * default is {@link Clock#systemUTC()} so behaviour is unchanged.
     */
    private static volatile Clock clock = Clock.systemUTC();

    /**
     * Set the validator clock (for tests only). Production code should not
     * call this — Spring users should rely on the {@code Clock} bean wired
     * into service code, and validator calls from services should pass the
     * bookended {@code now()} when present.
     */
    public static void setClock(Clock testClock) {
        clock = testClock;
    }

    public static void clearClock() {
        clock = Clock.systemUTC();
    }

    private static Instant now() {
        return clock.instant();
    }

    public static void setProperties(VenueBookingProperties props) {
        properties = props;
    }

    private static int getOperatingStartHour() {
        return properties != null ? properties.getOperatingStartHour() : 6;
    }

    private static int getOperatingEndHour() {
        return properties != null ? properties.getOperatingEndHour() : 18;
    }

    private static long getBufferTimeMinutes() {
        return properties != null ? properties.getBufferTimeMinutes() : 15;
    }

    private static long getTimeSlotIncrementMinutes() {
        return properties != null ? properties.getTimeSlotIncrementMinutes() : 15;
    }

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
        if (startTime.isBefore(now())) {
            throw new BadRequestException("Booking start time cannot be in the past");
        }
        validateTimeRangeShape(startTime, endTime);
    }

    /**
     * Like {@link #validateTimeRange(Instant, Instant)}, but skips the
     * "start time cannot be in the past" guard. Used by extension flows
     * where the booking start time has legitimately already passed
     * (the user is mid-booking or about to start).
     */
    public static void validateExtensionTimeRange(Instant startTime, Instant endTime) {
        if (startTime == null || endTime == null) {
            throw new BadRequestException("Start time and end time are required");
        }
        validateTimeRangeShape(startTime, endTime);
    }

    private static void validateTimeRangeShape(Instant startTime, Instant endTime) {
        if (!endTime.isAfter(startTime)) {
            throw new BadRequestException("End time must be after start time");
        }

        long slotIncrement = getTimeSlotIncrementMinutes();
        LocalDateTime startLocal = LocalDateTime.ofInstant(startTime, DEFAULT_ZONE);
        LocalDateTime endLocal = LocalDateTime.ofInstant(endTime, DEFAULT_ZONE);

        int startMinutes = startLocal.getMinute();
        int endMinutes = endLocal.getMinute();

        String incrementExamples = buildIncrementExamples(slotIncrement);

        if (startMinutes % slotIncrement != 0) {
            throw new BadRequestException(
                    "Booking start time must be on a " + slotIncrement + "-minute increment ("
                            + incrementExamples + "). " +
                    "Current: " + startMinutes + " minutes"
            );
        }

        if (endMinutes % slotIncrement != 0) {
            throw new BadRequestException(
                    "Booking end time must be on a " + slotIncrement + "-minute increment ("
                            + incrementExamples + "). " +
                    "Current: " + endMinutes + " minutes"
            );
        }
    }

    /**
     * Builds the example list "00, 05, 10, …, 55" for the current slot
     * increment. Used in error messages so users see valid minute marks.
     */
    private static String buildIncrementExamples(long slotIncrement) {
        if (slotIncrement <= 0 || slotIncrement >= 60 || 60 % slotIncrement != 0) {
            return String.valueOf(slotIncrement) + "-minute steps";
        }
        StringBuilder sb = new StringBuilder();
        for (long m = 0; m < 60; m += slotIncrement) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(m < 10 ? "0" + m : String.valueOf(m));
        }
        return sb.toString();
    }

    public static void validateWithinOperatingHours(Instant startTime, Instant endTime) {
        int startHour = getOperatingStartHour();
        int endHour = getOperatingEndHour();
        
        LocalDateTime startLocal = LocalDateTime.ofInstant(startTime, DEFAULT_ZONE);
        LocalDateTime endLocal = LocalDateTime.ofInstant(endTime, DEFAULT_ZONE);

        if (startLocal.getHour() < startHour || startLocal.getHour() >= endHour) {
            throw new BadRequestException(
                    "Booking must start between " + startHour + ":00 AM and before " + endHour + ":00 PM"
            );
        }

        if (endLocal.getHour() > endHour ||
                (endLocal.getHour() == endHour &&
                        (endLocal.getMinute() > 0 || endLocal.getSecond() > 0 || endLocal.getNano() > 0))) {
            throw new BadRequestException("Booking must end at or before " + endHour + ":00 PM");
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
        long bufferMinutes = getBufferTimeMinutes();
        
        Instant startWithBuffer = startTime.minus(bufferMinutes, ChronoUnit.MINUTES);
        Instant endWithBuffer = endTime.plus(bufferMinutes, ChronoUnit.MINUTES);

        List<VenueBooking> conflictingBookings = repository.findBookingsNearTimeSlot(
                venueId,
                startWithBuffer,
                endWithBuffer
        );

        if (excludeBookingId != null) {
            conflictingBookings = conflictingBookings.stream()
                    .filter(b -> !b.getId().equals(excludeBookingId))
                    .toList();
        }

        if (!conflictingBookings.isEmpty()) {
            throw new ConflictException(
                    "Time slot overlaps with another booking or violates the minimum "
                            + bufferMinutes + "-minute buffer rule."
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

    public static void validateCheckInTime(Instant bookingStartTime, int allowedMinutesBefore) {
        if (bookingStartTime == null) {
            throw new BadRequestException("Booking start time is required");
        }

        Instant now = now();
        Instant earliestCheckInTime = bookingStartTime.minus(allowedMinutesBefore, ChronoUnit.MINUTES);

        if (now.isBefore(earliestCheckInTime)) {
            throw new BadRequestException(
                    "Cannot check in yet. Check-in opens " + allowedMinutesBefore + " minutes before the scheduled start time."
            );
        }
    }

    public static boolean isCheckInLate(Instant bookingStartTime) {
        if (bookingStartTime == null) {
            return false;
        }
        return now().isAfter(bookingStartTime);
    }

    public static long getCheckInDelayMinutes(Instant bookingStartTime) {
        if (bookingStartTime == null) {
            return 0;
        }
        Instant now = now();
        if (now.isBefore(bookingStartTime)) {
            return 0;
        }
        return ChronoUnit.MINUTES.between(bookingStartTime, now);
    }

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

    public static boolean isCheckoutEarly(Instant bookingEndTime) {
        if (bookingEndTime == null) {
            return false;
        }
        return now().isBefore(bookingEndTime);
    }

    public static long getEarlyCheckoutMinutes(Instant bookingEndTime) {
        if (bookingEndTime == null) {
            return 0;
        }
        Instant now = now();
        if (now.isAfter(bookingEndTime)) {
            return 0;
        }
        return ChronoUnit.MINUTES.between(now, bookingEndTime);
    }
}
