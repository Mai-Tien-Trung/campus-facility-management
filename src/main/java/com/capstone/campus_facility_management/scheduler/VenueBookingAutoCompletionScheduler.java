package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckoutType;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Tự hoàn thành booking đã check-in khi hết giờ nhưng người dùng không check-out.
 * Đây không phải vi phạm nên tuyệt đối không áp dụng phạt điểm uy tín.
 */
@Component
@Slf4j
public class VenueBookingAutoCompletionScheduler {

    public static final String AUTO_CHECKOUT_NOTE = "Hệ thống tự hoàn thành do đã hết giờ đặt.";

    private final VenueBookingRepository venueBookingRepository;
    private final BookingExtensionService extensionService;
    private final Clock clock;

    public VenueBookingAutoCompletionScheduler(
            VenueBookingRepository venueBookingRepository,
            BookingExtensionService extensionService,
            Clock clock) {
        this.venueBookingRepository = venueBookingRepository;
        this.extensionService = extensionService;
        this.clock = clock;
    }

    @Scheduled(cron = "0 */5 * * * *")
    @Transactional
    public void completeExpiredCheckedInBookings() {
        Instant now = clock.instant();
        List<VenueBooking> expiredBookings = venueBookingRepository.findBookingsReadyForAutoCompletion(now);
        int completedCount = 0;

        for (VenueBooking booking : expiredBookings) {
            // Re-check để bảo vệ khi dữ liệu thay đổi giữa lúc query và xử lý.
            if (booking.getStatus() != VenueBookingStatus.CONFIRMED
                    || booking.getCheckInStatus() != VenueCheckInStatus.CHECKED_IN
                    || booking.getEndTime() == null
                    || booking.getEndTime().isAfter(now)) {
                continue;
            }

            booking.setStatus(VenueBookingStatus.COMPLETED);
            booking.setCheckoutType(VenueCheckoutType.AUTO);
            booking.setCheckedOutAt(booking.getEndTime());
            booking.setCheckoutNote(AUTO_CHECKOUT_NOTE);
            venueBookingRepository.save(booking);

            extensionService.rejectPendingExtensions(
                    booking.getId(), BookingExtensionService.CASCADE_REASON_AUTO_COMPLETION);
            completedCount++;

            log.info("Booking {} auto-completed at endTime {} without penalty",
                    booking.getId(), booking.getEndTime());
        }

        if (completedCount > 0) {
            log.info("Venue booking auto-completion finished: {} bookings completed", completedCount);
        }
    }
}
