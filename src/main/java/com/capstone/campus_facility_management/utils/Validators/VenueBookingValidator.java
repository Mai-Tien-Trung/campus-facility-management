package com.capstone.campus_facility_management.utils.Validators;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

public class VenueBookingValidator {

    // Operating hours: 6 AM to 6 PM (18:00)
    private static final int OPERATING_START_HOUR = 6;
    private static final int OPERATING_END_HOUR = 18;

    // Buffer time between bookings: 15-20 minutes (use 15 as minimum)
    private static final long BUFFER_TIME_MINUTES = 15;

    /**     * Validates if the booking time is within operating hours (6 AM - 6 PM)     * @param startTime booking start time     * @param endTime booking end time     * @param timeZone timezone to use for hour comparison (default: UTC+7 for Vietnam)     * @return true if booking is within operating hours     */
    public static boolean isWithinOperatingHours(Instant startTime, Instant endTime, String timeZone) {
        ZoneId zoneId = timeZone != null ? ZoneId.of(timeZone) : ZoneId.of("Asia/Ho_Chi_Minh");

        LocalDateTime startLocal = LocalDateTime.ofInstant(startTime, zoneId);
        LocalDateTime endLocal = LocalDateTime.ofInstant(endTime, zoneId);

        int startHour = startLocal.getHour();
        int endHour = endLocal.getHour();

        // Start time must be >= 6 AM and end time must be <= 6 PM
        return startHour >= OPERATING_START_HOUR
                && endHour <= OPERATING_END_HOUR
                && (endHour < OPERATING_END_HOUR || endLocal.getMinute() == 0);
    }

    /**     * Validates if there is sufficient buffer time (15+ minutes) between this booking and adjacent bookings     * @param minutesBefore minutes before this booking ends to the next booking starts     * @param minutesAfter minutes after this booking ends to the next booking starts     * @return true if buffer time is sufficient     */
    public static boolean hasBufferTime(long minutesBefore, long minutesAfter) {
        return minutesBefore >= BUFFER_TIME_MINUTES && minutesAfter >= BUFFER_TIME_MINUTES;
    }

    /**     * Calculates exact minutes between two instants     */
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
}