package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.service.BorrowOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Hai job định kỳ cho workflow OVERDUE:
 *
 * <ol>
 *   <li><b>markOverdue</b> — quét đơn BORROWED quá hạn trả → OVERDUE + notify admin.</li>
 *   <li><b>remindDeadline</b> — quét đơn BORROWED sắp đến hạn → nhắc borrower.</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowOverdueScheduler {

    private final BorrowOverdueService borrowOverdueService;

    /**
     * Poll interval từ {@code app.borrow.overdue.poll-interval} (default 60s).
     * Chuyển BORROWED → OVERDUE khi expectedReturnDate đã qua.
     */
    @Scheduled(fixedRateString = "#{@borrowTimingProperties.overdue.pollInterval.toMillis()}")
    public void markOverdueBorrows() {
        try {
            int count = borrowOverdueService.markOverdueBorrows();
            if (count > 0) {
                log.info("Overdue job: {} request(s) moved to OVERDUE", count);
            }
        } catch (Exception e) {
            log.error("Overdue mark job failed", e);
        }
    }

    /**
     * Chạy mỗi giờ — gửi email nhắc borrower trước hạn trả.
     * Điều chỉnh qua {@code app.borrow.overdue.reminder-before} (default 24h).
     */
    @Scheduled(fixedRate = 3_600_000L)
    public void remindApproachingDeadlines() {
        try {
            int count = borrowOverdueService.remindApproachingDeadline();
            if (count > 0) {
                log.info("Return deadline reminder: sent for {} request(s)", count);
            }
        } catch (Exception e) {
            log.error("Return deadline reminder job failed", e);
        }
    }
}
