package com.capstone.campus_facility_management.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Request to configure equipment suggestions for a venue.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentSuggestionRequest {
    private Integer venueId;
    private UUID equipmentId;
    private Integer priority;
    private Integer minCapacity;
    private Integer maxCapacity;
    private Integer suggestedQuantity;
}