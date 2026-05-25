package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.entity.VenueBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface VenueBookingRepository extends JpaRepository<VenueBooking, Integer> {

    @Query("""
        select case when count(vb) > 0 then true else false end
        from VenueBooking vb
        where vb.venue.id = :venueId
          and vb.status <> com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CANCELLED
          and vb.startTime < :endTime
          and vb.endTime > :startTime
    """)
    boolean existsOverlappingBooking(
            @Param("venueId") Integer venueId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime
    );
}