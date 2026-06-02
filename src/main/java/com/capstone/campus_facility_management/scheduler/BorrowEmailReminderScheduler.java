package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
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

    @Value("${app.borrow.email.reminder.pending-hours:24}")
    private long stalePendingHours;

    @Value("${app.borrow.email.reminder.pickup-hours-before:24}")
    private long pickupHoursBefore;

    /** Quét đơn PENDING quá hạn và nhắc admin — mỗi giờ. */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional(readOnly = true)
    public void remindStalePendingRequests() {
        try {
            OffsetDateTime cutoff = OffsetDateTime.now().minusHours(stalePendingHours);
            List<BorrowRequest> stale = borrowRequestRepository.findStalePendingRequests(cutoff);
            if (stale.isEmpty()) {
                return;
            }
            for (BorrowRequest request : stale) {
                long hoursOld = Duration.between(request.getCreatedAt(), OffsetDateTime.now()).toHours();
                borrowNotificationService.remindAdminStalePending(request, hoursOld);
            }
            log.info("Stale PENDING reminder dispatched for {} request(s) (>= {}h old)",
                    stale.size(), stalePendingHours);
        } catch (Exception e) {
            log.error("Stale PENDING reminder job failed", e);
        }
    }

    /** Nhắc user về lịch nhận thiết bị sắp tới — mỗi giờ. */
    @Scheduled(cron = "0 30 * * * *")
    @Transactional(readOnly = true)
    public void remindUpcomingPickups() {
        try {
            OffsetDateTime now = OffsetDateTime.now();
            OffsetDateTime upper = now.plusHours(pickupHoursBefore);
            List<BorrowRequest> upcoming = borrowRequestRepository.findApprovedDueWithin(now, upper);
            if (upcoming.isEmpty()) {
                return;
            }
            for (BorrowRequest request : upcoming) {
                long hoursLeft = Duration.between(now, request.getExpectedBorrowDate()).toHours();
                borrowNotificationService.remindUserPickup(request, Math.max(0, hoursLeft));
            }
            log.info("Pickup reminder dispatched for {} request(s) (window {}h)",
                    upcoming.size(), pickupHoursBefore);
        } catch (Exception e) {
            log.error("Pickup reminder job failed", e);
        }
    }
}
