package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.entity.BorrowInAppSent;
import com.capstone.campus_facility_management.repository.BorrowInAppSentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowInAppIdempotencyService {

    private final BorrowInAppSentRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markSent(UUID borrowRequestId, String notificationType, UUID userId) {
        try {
            if (repository.existsByBorrowRequestIdAndNotificationTypeAndUserId(
                    borrowRequestId, notificationType, userId)) {
                return false;
            }
            repository.save(BorrowInAppSent.builder()
                    .borrowRequestId(borrowRequestId)
                    .notificationType(notificationType)
                    .userId(userId)
                    .build());
            return true;
        } catch (Exception e) {
            log.warn("[InApp] markSent conflict request={} type={} user={}: {}",
                    borrowRequestId, notificationType, userId, e.getMessage());
            return false;
        }
    }
}
