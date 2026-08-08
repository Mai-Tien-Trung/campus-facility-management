package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowRequestHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BorrowRequestHistoryRepository extends JpaRepository<BorrowRequestHistory, UUID> {

    Page<BorrowRequestHistory> findByBorrowRequestIdOrderByCreatedAtDesc(
            UUID borrowRequestId, Pageable pageable);
}
