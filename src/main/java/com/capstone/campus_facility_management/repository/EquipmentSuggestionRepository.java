package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSuggestion;
import com.capstone.campus_facility_management.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EquipmentSuggestionRepository extends JpaRepository<EquipmentSuggestion, Integer> {

    /**
     * Find all active suggestions for a specific venue.
     * Orders by priority DESC (higher priority first).
     */
    @Query("""
        select es
        from EquipmentSuggestion es
        where es.venue.id = :venueId
          and es.isActive = true
        order by es.priority desc
    """)
    List<EquipmentSuggestion> findActiveByVenue(@Param("venueId") Integer venueId);

    /**
     * Find all active suggestions for a venue that match capacity constraints.
     * Filters by minCapacity <= venueCapacity and maxCapacity >= venueCapacity.
     */
    @Query("""
        select es
        from EquipmentSuggestion es
        where es.venue.id = :venueId
          and es.isActive = true
          and (es.minCapacity is null or es.minCapacity <= :capacity)
          and (es.maxCapacity is null or es.maxCapacity >= :capacity)
        order by es.priority desc
    """)
    List<EquipmentSuggestion> findSuggestionsForVenueWithCapacity(
            @Param("venueId") Integer venueId,
            @Param("capacity") Integer capacity
    );

    /**
     * Check if suggestion already exists for venue + equipment.
     */
    Optional<EquipmentSuggestion> findByVenueAndEquipment(Venue venue, Equipment equipment);

    /**
     * Find all suggestions for a venue (for admin management).
     */
    List<EquipmentSuggestion> findByVenue(Venue venue);
}