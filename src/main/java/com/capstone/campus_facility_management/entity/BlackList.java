package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

@Getter
@Setter
@Entity
@Table(name = "black_list")
public class BlackList {
    @Id
    @ColumnDefault("nextval('black_list_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "reason", length = Integer.MAX_VALUE)
    private String reason;

    @Size(max = 100)
    @Column(name = "violation_type", length = 100)
    private String violationType;

}