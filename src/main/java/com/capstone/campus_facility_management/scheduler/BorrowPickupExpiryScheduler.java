package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.service.BorrowAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Auto-expires APPROVED borrow requests past {@code expectedBorrowDate + gracePeriod}
 * → {@code NOT_COLLECTED}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowPickupExpiryScheduler {

    private final BorrowAdminService borrowAdminService;

    /** Poll interval from {@code app.borrow.pickup.expiry-poll-interval} (default 10s). */
    @Scheduled(fixedRateString = "#{@borrowTimingProperties.pickup.expiryPollInterval.toMillis()}")
    public void expireUncollectedApprovedRequests() {
        try {
            int updated = borrowAdminService.expireApprovedNotCollected();
            if (updated > 0) {
                log.info("Auto NOT_COLLECTED job updated {} request(s)", updated);
            }
        } catch (Exception e) {
            log.error("Pickup expiry job failed", e);
        }
    }
}
