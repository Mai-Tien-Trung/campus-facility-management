package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.EquipmentSuggestionRequest;
import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import com.capstone.campus_facility_management.service.EquipmentSuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Admin-only endpoints for configuring equipment suggestions for venues.
 */
@RestController
@RequestMapping("/api/v1/admin/equipment-suggestions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class EquipmentSuggestionController {

    private final EquipmentSuggestionService equipmentSuggestionService;

    /**
     * Configure a suggestion rule for a venue + equipment.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<Void>> configureSuggestion(
            @RequestBody EquipmentSuggestionRequest request
    ) {
        equipmentSuggestionService.configureSuggestion(
                request.getVenueId(),
                request.getEquipmentId(),
                request.getPriority(),
                request.getMinCapacity(),
                request.getMaxCapacity(),
                request.getSuggestedQuantity()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(null, "Equipment suggestion configured successfully."));
    }

    /**
     * Get all suggestions for a specific venue (for admin editing).
     */
    @GetMapping("/venue/{venueId}")
    public ResponseEntity<ApiResponse<List<SuggestedEquipmentResponse>>> getSuggestionsForVenue(
            @PathVariable Integer venueId
    ) {
        List<SuggestedEquipmentResponse> suggestions =
                equipmentSuggestionService.getSuggestionsForVenueAdmin(venueId);
        return ResponseEntity.ok(
                ApiResponse.ok(suggestions, "Suggestions retrieved successfully.")
        );
    }

    /**
     * Remove a suggestion rule.
     */
    @DeleteMapping("/{suggestionId}")
    public ResponseEntity<ApiResponse<Void>> removeSuggestion(
            @PathVariable Integer suggestionId
    ) {
        equipmentSuggestionService.removeSuggestion(suggestionId);
        return ResponseEntity.ok(
                ApiResponse.ok(null, "Suggestion removed successfully.")
        );
    }
}