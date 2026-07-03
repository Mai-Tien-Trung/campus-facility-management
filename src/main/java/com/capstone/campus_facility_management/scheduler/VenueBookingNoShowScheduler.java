package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Scheduler để phát hiện và đánh dấu các booking bị NO_SHOW.
 *
 * <p>Logic:
 * <ul>
 *   <li>Chạy mỗi 5 phút</li>
 *   <li>Tìm các booking CONFIRMED mà endTime đã qua và checkInStatus = NOT_CHECKED_IN</li>
 *   <li>Đánh dấu status = NO_SHOW</li>
 *   <li>Áp dụng penalty nếu trễ quá ngưỡng cho phép</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VenueBookingNoShowScheduler {

    private final VenueBookingRepository venueBookingRepository;
    private final VenueBookingPenaltyService penaltyService;

    /**
     * Ngưỡng trễ check-in (phút) để áp dụng penalty.
     * Mặc định: check-in sau giờ bắt đầu + 15 phút.
     */
    @Value("${app.booking.penalty-late-checkin-minutes:15}")
    private int penaltyLateCheckInMinutes;

    /**
     * Scheduler chạy mỗi 5 phút để phát hiện NO_SHOW.
     */
    @Scheduled(cron = "0 */5 * * * *")
    @Transactional
    public void detectNoShows() {
        log.debug("Running scheduled task: detect NO_SHOW bookings");

        try {
            Instant now = Instant.now();
            List<VenueBooking> potentialNoShows = venueBookingRepository.findPotentialNoShows(now);

            int markedCount = 0;
            int penaltyAppliedCount = 0;

            for (VenueBooking booking : potentialNoShows) {
                // Re-check: only mark as NO_SHOW if still not checked in
                if (booking.getCheckInStatus() == VenueCheckInStatus.NOT_CHECKED_IN
                        && booking.getStatus() == VenueBookingStatus.CONFIRMED) {

                    booking.setStatus(VenueBookingStatus.NO_SHOW);
                    venueBookingRepository.save(booking);
                    markedCount++;

                    log.info("Booking {} marked as NO_SHOW for user {} (venue: {}, startTime: {})",
                            booking.getId(),
                            booking.getUser() != null ? booking.getUser().getEmail() : "unknown",
                            booking.getVenue() != null ? booking.getVenue().getName() : "unknown",
                            booking.getStartTime());

                    // Apply penalty if late beyond threshold
                    long lateMinutes = calculateLateMinutes(booking.getStartTime(), now);
                    if (lateMinutes >= penaltyLateCheckInMinutes && booking.getUser() != null) {
                        try {
                            penaltyService.applyNoShowPenalty(booking.getUser().getId(), booking.getId(), lateMinutes);

                            // Track penalty on booking
                            booking.setPenaltyApplied(true);
                            venueBookingRepository.save(booking);

                            penaltyAppliedCount++;
                            log.info("Penalty applied for NO_SHOW booking {}: late {} minutes",
                                    booking.getId(), lateMinutes);
                        } catch (Exception e) {
                            log.error("Failed to apply penalty for booking {}", booking.getId(), e);
                        }
                    }
                }
            }

            if (markedCount > 0) {
                log.info("NO_SHOW detection completed: {} bookings marked as NO_SHOW, {} penalties applied",
                        markedCount, penaltyAppliedCount);
            }
        } catch (Exception e) {
            log.error("Error during NO_SHOW detection", e);
        }
    }

    private long calculateLateMinutes(Instant startTime, Instant now) {
        if (startTime == null || now.isBefore(startTime)) {
            return 0;
        }
        return ChronoUnit.MINUTES.between(startTime, now);
    }
}
