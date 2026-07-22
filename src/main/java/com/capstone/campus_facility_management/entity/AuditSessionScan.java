package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.AuditScanResult;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "audit_session_scans")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditSessionScan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "audit_session_id", nullable = false, updatable = false)
    private UUID auditSessionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "audit_session_item_id", nullable = false)
    private AuditSessionItem auditSessionItem;

    @Column(name = "equipment_id", nullable = false, updatable = false)
    private UUID equipmentId;

    @Column(name = "label_no", length = 10)
    private String labelNo;

    @Column(name = "label_code", nullable = false, length = 100)
    private String labelCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "scan_result", nullable = false, length = 30)
    private AuditScanResult scanResult;

    @Column(name = "scanned_by")
    private UUID scannedBy;

    @CreatedDate
    @Column(name = "scanned_at", nullable = false, updatable = false)
    private OffsetDateTime scannedAt;
}
