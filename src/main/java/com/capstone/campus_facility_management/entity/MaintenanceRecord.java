package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "maintenance_records")
public class MaintenanceRecord {
    @Id
    @ColumnDefault("nextval('maintenance_records_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id")
    private User admin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equip_id")
    private Equipment equip;

    @Column(name = "fault_description", length = Integer.MAX_VALUE)
    private String faultDescription;

    @Column(name = "repair_action", length = Integer.MAX_VALUE)
    private String repairAction;

    @Column(name = "repair_cost", precision = 12, scale = 2)
    private BigDecimal repairCost;

    @Size(max = 255)
    @Column(name = "provider_name")
    private String providerName;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Size(max = 50)
    @Column(name = "status", length = 50)
    private String status;

}