package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.VenueBooking;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VenueRepository extends JpaRepository<VenueBooking, Integer> {
}
