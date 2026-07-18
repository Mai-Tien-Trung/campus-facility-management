package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowExtensionEmailSent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowExtensionEmailSentRepository extends JpaRepository<BorrowExtensionEmailSent, UUID> {

    boolean existsByExtensionIdAndEmailTypeAndRecipientEmail(
            UUID extensionId, String emailType, String recipientEmail);
}
