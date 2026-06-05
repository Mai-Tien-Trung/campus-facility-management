package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.VenueBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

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

    @Query("""
                select vb
                from VenueBooking vb
                where vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
                  and vb.endTime > :now
                order by vb.startTime asc
            """)
    List<VenueBooking> findActiveBookings(@Param("now") Instant now);

    @Query("""
                select vb
                from VenueBooking vb
                order by vb.createdAt desc
            """)
    List<VenueBooking> findAllBookings();

    @Query("""
                select vb
                from VenueBooking vb
                where vb.venue.id = :venueId
                  and vb.status <> com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CANCELLED
                  and (
                    (vb.startTime <= :startTime and vb.endTime > :startTime)
                    or (vb.startTime < :endTime and vb.endTime >= :endTime)
                  )
                order by vb.startTime asc
            """)
    List<VenueBooking> findBookingsNearTimeSlot(
            @Param("venueId") Integer venueId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime
    );
}

//      and vb.endTime > :now //for future booking
//      and vb.startTime <= :now and vb.endTime > :now //for current booking