package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowRequestDetailRepository extends JpaRepository<BorrowRequestDetail, UUID>,
        JpaSpecificationExecutor<BorrowRequestDetail> {
}
