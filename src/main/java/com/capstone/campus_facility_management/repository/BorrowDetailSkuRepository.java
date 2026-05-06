package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowDetailSkuRepository extends JpaRepository<BorrowDetailSku, UUID>,
        JpaSpecificationExecutor<BorrowDetailSku> {
}
