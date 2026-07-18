package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.entity.BorrowExtensionInAppSent;
import com.capstone.campus_facility_management.repository.BorrowExtensionInAppSentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowExtensionInAppIdempotencyService {

    private final BorrowExtensionInAppSentRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markSent(UUID extensionId, String notificationType, UUID userId) {
        try {
            if (repository.existsByExtensionIdAndNotificationTypeAndUserId(
                    extensionId, notificationType, userId)) {
                return false;
            }
            repository.save(BorrowExtensionInAppSent.builder()
                    .extensionId(extensionId)
                    .notificationType(notificationType)
                    .userId(userId)
                    .build());
            return true;
        } catch (Exception e) {
            log.warn("[BorrowExtensionInApp] markSent conflict extension={} type={} user={}: {}",
                    extensionId, notificationType, userId, e.getMessage());
            return false;
        }
    }
}
