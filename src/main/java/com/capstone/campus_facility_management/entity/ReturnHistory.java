package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "return_history")
public class ReturnHistory {
    @Id
    @ColumnDefault("nextval('return_history_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id")
    private BorrowRequest request;

    @Column(name = "actual_return_date")
    private Instant actualReturnDate;

    @ColumnDefault("false")
    @Column(name = "is_damaged")
    private Boolean isDamaged;

    @Column(name = "damage_description", length = Integer.MAX_VALUE)
    private String damageDescription;

    @Size(max = 255)
    @Column(name = "evidence_img_url")
    private String evidenceImgUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by")
    private User verifiedBy;

}