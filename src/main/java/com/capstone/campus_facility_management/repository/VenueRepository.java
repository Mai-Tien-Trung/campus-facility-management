package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface VenueRepository extends JpaRepository<Venue, Integer> {

    /**
     * Find venues by status in the given collection.
     * Used for user-side filtering (only ACTIVE + MAINTENANCE).
     */
    List<Venue> findByStatusIn(Collection<VenueStatus> statuses);
}
