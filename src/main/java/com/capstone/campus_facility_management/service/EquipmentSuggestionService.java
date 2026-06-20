package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import java.util.List;

public interface EquipmentSuggestionService {

    /**
     * Get smart equipment suggestions for a specific venue booking.
     * Applies filters like capacity, availability, and priority.
     *
     * @param venueId the venue being booked
     * @return list of suggested equipment, sorted by priority
     */
    List<SuggestedEquipmentResponse> suggestEquipmentForVenue(Integer venueId);

    /**
     * Admin: Configure suggestion for a venue + equipment.
     * If already exists, update it; otherwise create new.
     */
    void configureSuggestion(
            Integer venueId,
            java.util.UUID equipmentId,
            Integer priority,
            Integer minCapacity,
            Integer maxCapacity,
            Integer suggestedQuantity
    );

    /**
     * Admin: Remove a suggestion rule.
     */
    void removeSuggestion(Integer suggestionId);

    /**
     * Admin: Get all suggestions for a venue (for editing).
     */
    List<SuggestedEquipmentResponse> getSuggestionsForVenueAdmin(Integer venueId);

    /**
     * Admin: Bulk create suggestions based on event type/category.
     * E.g., "Conference" type → auto-suggest projector, screen, mics for all large venues.
     */
    void createDefaultSuggestionsForEventType(String eventType);
}