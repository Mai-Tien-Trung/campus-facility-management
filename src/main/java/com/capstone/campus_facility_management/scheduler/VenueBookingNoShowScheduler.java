package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Scheduler to detect and mark bookings as NO_SHOW.
 *
 * <ul>
 *   <li>Runs every 5 minutes</li>
 *   <li>Finds CONFIRMED bookings where startTime + 30 min has passed and checkInStatus = NOT_CHECKED_IN</li>
 *   <li>Marks status = NO_SHOW</li>
 *   <li>Applies penalty if late beyond threshold</li>
 *   <li>C1 cascade: rejects all PENDING extensions for that booking</li>
 * </ul>
 */
@Component
@Slf4j
public class VenueBookingNoShowScheduler {

    private final VenueBookingRepository venueBookingRepository;
    private final BookingExtensionRequestRepository extensionRepository;
    private final VenueBookingPenaltyService penaltyService;
    private final VenueInAppNotificationService notificationService;
    private final Clock clock;

    public VenueBookingNoShowScheduler(
            VenueBookingRepository venueBookingRepository,
            BookingExtensionRequestRepository extensionRepository,
            VenueBookingPenaltyService penaltyService,
            VenueInAppNotificationService notificationService,
            Clock clock) {
        this.venueBookingRepository = venueBookingRepository;
        this.extensionRepository = extensionRepository;
        this.penaltyService = penaltyService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    /**
     * Grace period after startTime (minutes) before a booking is considered a no-show.
     */
    @Value("${app.booking.late-check-in-threshold-minutes:30}")
    private int lateCheckInThresholdMinutes;

    /**
     * Late-check-in threshold for applying a penalty (minutes past startTime).
     * Defaults to 15 — configurable via app.booking.penalty-late-checkin-minutes.
     */
    @Value("${app.booking.penalty-late-checkin-minutes:15}")
    private int penaltyLateCheckInMinutes;

    /** Số điểm uy tín thực tế bị trừ khi vắng mặt. */
    @Value("${app.booking.penalty-tokens:10}")
    private int penaltyTokens;

    @Scheduled(cron = "0 */5 * * * *")
    @Transactional
    public void detectNoShows() {
        log.debug("Running scheduled task: detect NO_SHOW bookings");

        try {
            Instant now = clock.instant();
            Instant noShowCutoff = now.minus(lateCheckInThresholdMinutes, ChronoUnit.MINUTES);
            List<VenueBooking> potentialNoShows = venueBookingRepository.findPotentialNoShows(noShowCutoff);

            int markedCount = 0;
            int penaltyAppliedCount = 0;

            for (VenueBooking booking : potentialNoShows) {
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

                    // C1 cascade: auto-reject all PENDING extensions for this booking
                    rejectPendingExtensions(booking.getId());

                    // Apply penalty if late beyond threshold
                    long lateMinutes = calculateLateMinutes(booking.getStartTime(), now);
                    if (lateMinutes >= penaltyLateCheckInMinutes && booking.getUser() != null) {
                        try {
                            penaltyService.applyNoShowPenalty(
                                    booking.getUser().getId(), booking.getId(), lateMinutes);
                            booking.setPenaltyApplied(true);
                            booking.setPenaltyTokens(penaltyTokens);
                            venueBookingRepository.save(booking);
                            penaltyAppliedCount++;
                            log.info("Penalty applied for NO_SHOW booking {}: late {} minutes",
                                    booking.getId(), lateMinutes);
                        } catch (Exception e) {
                            log.error("Failed to apply penalty for booking {}", booking.getId(), e);
                        }
                    }

                    // Gửi thông báo in-app cho người đặt sảnh
                    try {
                        notificationService.notifyRequesterNoShow(booking);
                    } catch (Exception e) {
                        log.error("Failed to send no-show notification for booking {}", booking.getId(), e);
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

    /**
     * C1 cascade – rejects every PENDING extension for a booking that has
     * reached a terminal state (NO_SHOW / CANCELLED / COMPLETED).
     */
    private void rejectPendingExtensions(Integer bookingId) {
        List<BookingExtensionRequest> pending = extensionRepository
                .findByBookingIdAndStatus(bookingId, BookingExtensionRequest.ExtensionStatus.PENDING);
        Instant now = clock.instant();
        for (BookingExtensionRequest ext : pending) {
            ext.setStatus(BookingExtensionRequest.ExtensionStatus.REJECTED);
            ext.setDecidedAt(now);
            ext.setAdminNote(BookingExtensionService.CASCADE_REASON_NO_SHOW);
            extensionRepository.save(ext);
            log.info("Auto-rejected extension {} for NO_SHOW booking {}", ext.getId(), bookingId);
        }
    }

    private long calculateLateMinutes(Instant startTime, Instant now) {
        if (startTime == null || now.isBefore(startTime)) {
            return 0;
        }
        return ChronoUnit.MINUTES.between(startTime, now);
    }
}
