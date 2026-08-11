package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.AuditScanResult;
import com.capstone.campus_facility_management.entity.AuditSessionScan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AuditSessionScanRepository extends JpaRepository<AuditSessionScan, UUID> {

    Page<AuditSessionScan> findByAuditSessionId(UUID auditSessionId, Pageable pageable);

    List<AuditSessionScan> findByAuditSessionId(UUID auditSessionId);

    Page<AuditSessionScan> findByAuditSessionIdAndScanResult(
            UUID auditSessionId,
            AuditScanResult scanResult,
            Pageable pageable
    );

    List<AuditSessionScan> findByAuditSessionIdAndScanResult(
            UUID auditSessionId,
            AuditScanResult scanResult
    );

    boolean existsByAuditSessionIdAndLabelCodeAndScanResult(
            UUID auditSessionId,
            String labelCode,
            AuditScanResult scanResult
    );

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AuditSessionScan s WHERE s.auditSessionId = :auditSessionId")
    void deleteByAuditSessionId(@Param("auditSessionId") UUID auditSessionId);
}
