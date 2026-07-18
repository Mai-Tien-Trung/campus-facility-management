package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.service.BorrowExtensionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Mạng lưới an toàn: định kỳ revalidate các yêu cầu gia hạn đang chờ (PENDING) đơn DRAFT.
 *
 * <p>Các hook chuyển trạng thái (cancel / submit / promote) đã revalidate ngay lập tức;
 * scheduler này chỉ để phòng trường hợp bỏ sót hoặc race condition.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowExtensionRevalidationScheduler {

    private final BorrowExtensionService borrowExtensionService;

    /** Chạy mỗi 5 phút — cùng nhịp với job promote DRAFT. */
    @Scheduled(cron = "0 */5 * * * *")
    public void revalidateWaitingExtensions() {
        try {
            borrowExtensionService.revalidateAllWaiting();
        } catch (Exception e) {
            log.error("Extension revalidation job failed", e);
        }
    }
}
