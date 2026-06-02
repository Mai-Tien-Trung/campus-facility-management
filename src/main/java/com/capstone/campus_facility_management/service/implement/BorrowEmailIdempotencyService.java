package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.entity.BorrowEmailSent;
import com.capstone.campus_facility_management.repository.BorrowEmailSentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Tách riêng để bảo đảm {@link Transactional} thực sự áp dụng — gọi qua bean khác
 * (proxy intercept), không bị bypass bởi self-invocation.
 *
 * <p>Mỗi lần insert chạy trong transaction MỚI — tránh việc unique-constraint
 * conflict làm rollback toàn bộ transaction nghiệp vụ ngoài (vd: tạo đơn mượn).</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowEmailIdempotencyService {

    private final BorrowEmailSentRepository repository;

    /**
     * Returns {@code true} nếu đây là lần đầu gửi loại email này cho recipient + đơn.
     * Trả {@code false} nếu đã từng gửi → caller phải bỏ qua.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markSent(UUID borrowRequestId, String emailType, String recipientEmail) {
        try {
            if (repository.existsByBorrowRequestIdAndEmailTypeAndRecipientEmail(
                    borrowRequestId, emailType, recipientEmail)) {
                return false;
            }
            repository.save(BorrowEmailSent.builder()
                    .borrowRequestId(borrowRequestId)
                    .emailType(emailType)
                    .recipientEmail(recipientEmail)
                    .build());
            return true;
        } catch (Exception e) {
            // Xử lý race: unique-constraint conflict → xem như đã gửi.
            log.warn("[BorrowEmail] markSent conflict request={} type={} recipient={}: {}",
                    borrowRequestId, emailType, recipientEmail, e.getMessage());
            return false;
        }
    }
}
