package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

@Getter
@Setter
@Entity
@Table(name = "equipments")
public class Equipment {
    @Id
    @ColumnDefault("nextval('equipments_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    private Integer id;

    @Size(max = 100)
    @NotNull
    @Column(name = "sku_code", nullable = false, length = 100)
    private String skuCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "model_id")
    private ProductModel model;

    @Size(max = 100)
    @Column(name = "brand", length = 100)
    private String brand;

    @Size(max = 50)
    @Column(name = "color", length = 50)
    private String color;

    @Size(max = 50)
    @Column(name = "status", length = 50)
    private String status;

    @Column(name = "current_condition", length = Integer.MAX_VALUE)
    private String currentCondition;

    @Size(max = 255)
    @Column(name = "qr_code_url")
    private String qrCodeUrl;

}