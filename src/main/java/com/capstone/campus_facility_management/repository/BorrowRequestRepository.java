package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowRequestRepository extends JpaRepository<BorrowRequest, UUID>,
        JpaSpecificationExecutor<BorrowRequest> {
}
