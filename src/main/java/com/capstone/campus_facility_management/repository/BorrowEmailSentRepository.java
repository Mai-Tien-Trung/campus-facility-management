package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowEmailSent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowEmailSentRepository extends JpaRepository<BorrowEmailSent, UUID> {

    boolean existsByBorrowRequestIdAndEmailTypeAndRecipientEmail(
            UUID borrowRequestId, String emailType, String recipientEmail);
}
