package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowExtensionInAppSent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowExtensionInAppSentRepository extends JpaRepository<BorrowExtensionInAppSent, UUID> {

    boolean existsByExtensionIdAndNotificationTypeAndUserId(
            UUID extensionId, String notificationType, UUID userId);
}
