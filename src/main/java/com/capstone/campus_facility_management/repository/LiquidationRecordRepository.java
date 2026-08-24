package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.LiquidationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.UUID;

@Repository
public interface LiquidationRecordRepository extends JpaRepository<LiquidationRecord, UUID> {

    @Query("""
            SELECT r FROM LiquidationRecord r
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(COALESCE(r.skuCode, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(r.buyer, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND r.soldAt >= COALESCE(:from, r.soldAt)
              AND r.soldAt <= COALESCE(:to, r.soldAt)
            ORDER BY r.soldAt DESC
            """)
    Page<LiquidationRecord> search(
            @Param("keyword") String keyword,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to,
            Pageable pageable);
}
