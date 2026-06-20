package com.capstone.campus_facility_management.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Response for suggested equipment when user books a venue.
 * Contains both equipment info and suggestion context.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuggestedEquipmentResponse {
    private UUID equipmentId;
    private String equipmentName;
    private String description;
    private String imageUrl;
    private String categoryName;
    private String brandName;

    /** How many units to suggest */
    private Integer suggestedQuantity;

    /** Current available quantity in stock */
    private Integer availableQuantity;

    /** Priority rank: 1=highest, used for sorting */
    private Integer priority;

    /** Why this equipment is suggested */
    private String reason;
}