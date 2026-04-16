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
@Table(name = "borrow_requests")
public class BorrowRequest {
    @Id
    @ColumnDefault("nextval('borrow_requests_id_seq'::regclass)")
    @Column(name = "id", nullable = false)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equip_id")
    private Equipment equip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private VenueBooking booking;

    @Size(max = 50)
    @Column(name = "status", length = 50)
    private String status;

    @Column(name = "borrow_date")
    private Instant borrowDate;

    @Column(name = "expected_return_date")
    private Instant expectedReturnDate;

    @Column(name = "note", length = Integer.MAX_VALUE)
    private String note;

}