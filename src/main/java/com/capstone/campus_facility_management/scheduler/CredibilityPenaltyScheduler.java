package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class CredibilityPenaltyScheduler {

    private final VenueBookingPenaltyService penaltyService;

    @Scheduled(cron = "0 */15 * * * *")
    public void restoreExpiredPenalties() {
        log.debug("Running scheduled task: restore expired credibility penalties");

        try {
            int restoredCount = penaltyService.restoreExpiredPenalties();

            if (restoredCount > 0) {
                log.info("Credibility penalty restoration completed: {} penalties restored", restoredCount);
            }
        } catch (Exception e) {
            log.error("Error during penalty restoration", e);
        }
    }
}