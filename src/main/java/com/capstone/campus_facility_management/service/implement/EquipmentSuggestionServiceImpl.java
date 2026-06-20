package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSuggestion;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSuggestionRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.EquipmentSuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class EquipmentSuggestionServiceImpl implements EquipmentSuggestionService {

    private final EquipmentSuggestionRepository suggestionRepository;
    private final VenueRepository venueRepository;
    private final EquipmentRepository equipmentRepository;

    @Override
    @Transactional(readOnly = true)
    public List<SuggestedEquipmentResponse> suggestEquipmentForVenue(Integer venueId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + venueId));

        // Get suggestions filtered by capacity
        List<EquipmentSuggestion> suggestions =
                suggestionRepository.findSuggestionsForVenueWithCapacity(
                        venueId,
                        venue.getCapacity() != null ? venue.getCapacity() : 0
                );

        return suggestions.stream()
                .map(this::toSuggestedResponse)
                .collect(Collectors.toList());
    }

    @Override
    public void configureSuggestion(
            Integer venueId,
            UUID equipmentId,
            Integer priority,
            Integer minCapacity,
            Integer maxCapacity,
            Integer suggestedQuantity
    ) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + venueId));

        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with id: " + equipmentId));

        // Check if suggestion already exists
        var existing = suggestionRepository.findByVenueAndEquipment(venue, equipment);

        if (existing.isPresent()) {
            // Update existing
            EquipmentSuggestion suggestion = existing.get();
            suggestion.setPriority(priority != null ? priority : suggestion.getPriority());
            suggestion.setMinCapacity(minCapacity);
            suggestion.setMaxCapacity(maxCapacity);
            suggestion.setSuggestedQuantity(suggestedQuantity != null ? suggestedQuantity : 1);
            suggestion.setUpdatedAt(Instant.now());
            suggestionRepository.save(suggestion);
        } else {
            // Create new
            EquipmentSuggestion suggestion = EquipmentSuggestion.builder()
                    .venue(venue)
                    .equipment(equipment)
                    .priority(priority != null ? priority : 0)
                    .minCapacity(minCapacity)
                    .maxCapacity(maxCapacity)
                    .suggestedQuantity(suggestedQuantity != null ? suggestedQuantity : 1)
                    .isActive(true)
                    .createdAt(Instant.now())
                    .build();
            suggestionRepository.save(suggestion);
        }
    }

    @Override
    public void removeSuggestion(Integer suggestionId) {
        EquipmentSuggestion suggestion = suggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found"));

        // Soft deactivate
        suggestion.setIsActive(false);
        suggestion.setUpdatedAt(Instant.now());
        suggestionRepository.save(suggestion);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuggestedEquipmentResponse> getSuggestionsForVenueAdmin(Integer venueId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found"));

        return suggestionRepository.findByVenue(venue).stream()
                .map(this::toSuggestedResponse)
                .collect(Collectors.toList());
    }

    @Override
    public void createDefaultSuggestionsForEventType(String eventType) {
        // Example: for "CONFERENCE" event type, create standard suggestions
        if ("CONFERENCE".equalsIgnoreCase(eventType)) {
            // This would be more sophisticated in production
            // Fetch all large venues (capacity >= 100) and suggest projector, screen, mics, etc.
            // For now, this is a placeholder for future expansion
        }
    }

    private SuggestedEquipmentResponse toSuggestedResponse(EquipmentSuggestion suggestion) {
        Equipment equipment = suggestion.getEquipment();
        return SuggestedEquipmentResponse.builder()
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .description(equipment.getDescription())
                .imageUrl(equipment.getImageUrl())
                .categoryName(equipment.getCategory() != null ? equipment.getCategory().getName() : "N/A")
                .brandName(equipment.getBrand() != null ? equipment.getBrand().getName() : "N/A")
                .suggestedQuantity(suggestion.getSuggestedQuantity())
                .availableQuantity(equipment.getAvailableQuantity())
                .priority(suggestion.getPriority())
                .reason("Recommended for " + suggestion.getVenue().getName())
                .build();
    }
}