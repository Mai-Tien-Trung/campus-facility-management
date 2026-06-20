package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import com.capstone.campus_facility_management.common.enums.VenueStatus;

import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "venues")
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Venue {
    @Id
    @ColumnDefault("nextval('venues_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Size(max = 255)
    @NotNull
    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "capacity")
    private Integer capacity;

    @Size(max = 255)
    @Column(name = "location")
    private String location;

    @Column(name = "description", length = Integer.MAX_VALUE)
    private String description;

    @OneToMany(mappedBy = "venue", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<VenueImage> images;

    @Column(name = "panorama_image_url", length = 1000)
    private String panoramaImageLink;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 50)
    private VenueStatus status;

    @Size(max = 255)
    @Column(name = "qr_code_url")
    private String qrCodeUrl;

}