package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowInAppSent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowInAppSentRepository extends JpaRepository<BorrowInAppSent, UUID> {

    boolean existsByBorrowRequestIdAndNotificationTypeAndUserId(
            UUID borrowRequestId, String notificationType, UUID userId);
}
