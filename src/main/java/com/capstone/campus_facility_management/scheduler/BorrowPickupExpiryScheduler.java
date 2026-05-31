package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.service.BorrowAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Auto-expires APPROVED borrow requests that were not collected within 24 hours
 * after {@code expectedBorrowDate} → {@code NOT_COLLECTED}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowPickupExpiryScheduler {

    private final BorrowAdminService borrowAdminService;

    /** Every 15 minutes. */
    @Scheduled(cron = "0 */15 * * * *")
    public void expireUncollectedApprovedRequests() {
        try {
            int updated = borrowAdminService.expireApprovedNotCollected();
            if (updated > 0) {
                log.debug("Pickup expiry job updated {} request(s)", updated);
            }
        } catch (Exception e) {
            log.error("Pickup expiry job failed", e);
        }
    }
}
