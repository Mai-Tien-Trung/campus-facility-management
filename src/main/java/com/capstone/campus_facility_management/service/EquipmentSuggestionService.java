package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import java.util.List;
import java.util.UUID;

public interface EquipmentSuggestionService {

    /**
     * Get smart equipment suggestions for a venue based on historical borrow patterns.
     * Ranks equipment by frequency: how often it was borrowed when this venue was booked.
     * Applies user-specific boost for equipment the requesting user has borrowed before.
     *
     * @param venueId the venue being booked
     * @param userId the user requesting suggestions (for personalization boost)
     * @return list of suggested equipment, sorted by hybrid frequency score
     */
    List<SuggestedEquipmentResponse> suggestEquipmentForVenue(Integer venueId, UUID userId);
}