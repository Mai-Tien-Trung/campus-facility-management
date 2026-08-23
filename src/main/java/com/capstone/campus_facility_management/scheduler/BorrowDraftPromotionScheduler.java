package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Quét định kỳ mỗi 5 phút, chuyển các đơn mượn DRAFT đã hết cửa sổ chỉnh sửa
 * sang trạng thái PENDING và thông báo cho admin.
 *
 * <p>Luồng: DRAFT (user còn 30 phút) → PENDING (admin thấy và có thể duyệt).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowDraftPromotionScheduler {

    private final BorrowRequestRepository borrowRequestRepository;
    private final BorrowNotificationService borrowNotificationService;
    private final BorrowTimingProperties borrowTiming;
    private final com.capstone.campus_facility_management.service.BorrowExtensionService borrowExtensionService;
    private final BorrowRequestHistoryService borrowRequestHistoryService;
    private final UserBlacklistService blacklistService;

    /** Chạy mỗi 5 phút. */
    @Scheduled(cron = "0 */5 * * * *")
    @Transactional
    public void promoteDraftRequests() {
        try {
            OffsetDateTime cutoff = OffsetDateTime.now().minus(borrowTiming.getDraft().getWindowPeriod());
            List<BorrowRequest> expired = borrowRequestRepository.findDraftRequestsPastWindow(cutoff);

            if (expired.isEmpty()) {
                return;
            }

            for (BorrowRequest request : expired) {
                try {
                    blacklistService.checkNotBlacklisted(
                            request.getRequesterId(), "gửi đơn mượn thiết bị cho Admin duyệt");
                } catch (RuntimeException ex) {
                    // Giữ DRAFT để người dùng vẫn có thể tự hủy; tuyệt đối không
                    // đẩy đơn bị hạn chế sang hàng chờ duyệt.
                    log.info("Skip DRAFT promotion for restricted requester {}: {}",
                            request.getRequesterId(), ex.getMessage());
                    continue;
                }
                BorrowStatus previous = request.getStatus();
                request.setStatus(BorrowStatus.PENDING);
                borrowRequestRepository.save(request);
                borrowRequestHistoryService.record(request, BorrowRequestHistoryAction.SUBMITTED,
                        previous, BorrowStatus.PENDING, null,
                        "Hết cửa sổ DRAFT — hệ thống chuyển sang PENDING.");
                // Thông báo admin về đơn mượn mới (chỉ gửi sau khi hết cửa sổ DRAFT)
                borrowNotificationService.onRequestCreated(request);
                // DRAFT rời pool → revalidate extension đang chờ đơn này.
                borrowExtensionService.revalidateWaitingExtensions(request.getId());
                log.info("DRAFT→PENDING promoted: id={}, requester={}", request.getId(), request.getRequesterId());
            }

            log.info("Draft promotion job: {} request(s) promoted to PENDING", expired.size());
        } catch (Exception e) {
            log.error("Draft promotion job failed", e);
        }
    }
}
