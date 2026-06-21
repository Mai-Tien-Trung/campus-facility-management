package com.capstone.campus_facility_management.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Projection for equipment frequency ranking.
 * Represents how often equipment was borrowed alongside venue bookings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentFrequency {
    private UUID equipmentId;
    private Long venueGlobalCount;      // how many times borrowed when ANY user booked this venue
    private Long userSpecificCount;     // how many times THIS user borrowed this equipment (any context)
    private Double hybridScore;         // computed: venueGlobalCount + (userSpecificCount * boost)
}