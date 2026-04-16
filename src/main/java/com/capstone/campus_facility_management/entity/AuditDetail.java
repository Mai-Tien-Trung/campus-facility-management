package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "audit_details")
public class AuditDetail {
    @Id
    @ColumnDefault("nextval('audit_details_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "audit_id")
    private Integer auditId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equip_id")
    private Equipment equip;

    @Column(name = "is_found")
    private Boolean isFound;

    @Column(name = "scanned_at")
    private Instant scannedAt;

    @Column(name = "note", length = Integer.MAX_VALUE)
    private String note;

    @Size(max = 255)
    @Column(name = "provider_name")
    private String providerName;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

}