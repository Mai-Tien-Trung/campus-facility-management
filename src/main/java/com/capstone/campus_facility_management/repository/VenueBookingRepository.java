package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.VenueBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VenueBookingRepository extends JpaRepository<VenueBooking, Integer> {

}
