package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Quét định kỳ và gửi 2 loại email reminder cho workflow đơn mượn:
 *
 * <ul>
 *     <li><b>A3 — Stale PENDING:</b> đơn chờ duyệt quá lâu → nhắc admin.</li>
 *     <li><b>U7 — Pickup reminder:</b> đơn APPROVED sắp tới hạn nhận → nhắc người mượn.</li>
 * </ul>
 *
 * Idempotency theo ngày: trong cùng một ngày chỉ gửi đúng 1 email cho mỗi (đơn, recipient).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowEmailReminderScheduler {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;

    /** Quét đơn PENDING quá hạn và nhắc admin — mỗi giờ. */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional(readOnly = true)
    public void remindStalePendingRequests() {
        try {
            Duration stalePendingPeriod = borrowTiming.getEmail().getReminder().getPendingPeriod();
            OffsetDateTime cutoff = OffsetDateTime.now().minus(stalePendingPeriod);
            List<BorrowRequest> stale = borrowRequestRepository.findStalePendingRequests(cutoff);
            if (stale.isEmpty()) {
                return;
            }
            for (BorrowRequest request : stale) {
                long hoursOld = Duration.between(request.getCreatedAt(), OffsetDateTime.now()).toHours();
                borrowNotificationService.remindAdminStalePending(request, hoursOld);
            }
            log.info("Stale PENDING reminder dispatched for {} request(s) (>= {} old)",
                    stale.size(), stalePendingPeriod);
        } catch (Exception e) {
            log.error("Stale PENDING reminder job failed", e);
        }
    }

    /**
     * Nhắc user về lịch nhận thiết bị sắp tới.
     * Poll 30s — pickupBefore phải &gt;= interval này (mặc định 24h) để không lỡ cửa sổ.
     */
    @Scheduled(fixedRate = 30_000)
    public void remindUpcomingPickups() {
        try {
            Duration pickupBefore = borrowTiming.getEmail().getReminder().getPickupBefore();
            OffsetDateTime now = OffsetDateTime.now();
            OffsetDateTime reminderUpper = now.plus(pickupBefore);
            List<BorrowRequest> upcoming = borrowRequestRepository.findApprovedNeedingPickupReminder(
                    reminderUpper);
            if (upcoming.isEmpty()) {
                return;
            }
            for (BorrowRequest request : upcoming) {
                Duration timeLeft = Duration.between(now, request.getExpectedBorrowDate());
                if (timeLeft.isNegative()) {
                    timeLeft = Duration.ZERO;
                }
                borrowNotificationService.remindUserPickup(request, timeLeft);
            }
            log.info("Pickup reminder dispatched for {} request(s) (upper={})",
                    upcoming.size(), reminderUpper);
        } catch (Exception e) {
            log.error("Pickup reminder job failed", e);
        }
    }
}
