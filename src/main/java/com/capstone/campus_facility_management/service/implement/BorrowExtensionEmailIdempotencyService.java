package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.entity.BorrowExtensionEmailSent;
import com.capstone.campus_facility_management.repository.BorrowExtensionEmailSentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowExtensionEmailIdempotencyService {

    private final BorrowExtensionEmailSentRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markSent(UUID extensionId, String emailType, String recipientEmail) {
        try {
            if (repository.existsByExtensionIdAndEmailTypeAndRecipientEmail(
                    extensionId, emailType, recipientEmail)) {
                return false;
            }
            repository.save(BorrowExtensionEmailSent.builder()
                    .extensionId(extensionId)
                    .emailType(emailType)
                    .recipientEmail(recipientEmail)
                    .build());
            return true;
        } catch (Exception e) {
            log.warn("[BorrowExtensionEmail] markSent conflict extension={} type={} recipient={}: {}",
                    extensionId, emailType, recipientEmail, e.getMessage());
            return false;
        }
    }
}
