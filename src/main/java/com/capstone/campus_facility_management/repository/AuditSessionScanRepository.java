package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.AuditScanResult;
import com.capstone.campus_facility_management.entity.AuditSessionScan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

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

    void deleteByAuditSessionId(UUID auditSessionId);
}
