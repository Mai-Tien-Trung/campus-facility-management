package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.VenueRequest;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.service.VenueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/venues")
@RequiredArgsConstructor
public class VenueController {

    private final VenueService venueService;

    // -------------------------------------------------------
    // GET ALL
    // -------------------------------------------------------
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueResponse[]>> getAllVenues() {
        VenueResponse[] venues = venueService.getAllVenues();
        return ResponseEntity.ok(
                ApiResponse.ok(venues, "Venues retrieved successfully.")
        );
    }

    // -------------------------------------------------------
    // GET BY ID
    // -------------------------------------------------------
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueResponse>> getVenueById(@PathVariable int id) {
        VenueResponse venue = venueService.getVenueById(id);
        return ResponseEntity.ok(
                ApiResponse.ok(venue, "Venue retrieved successfully.")
        );
    }

    // -------------------------------------------------------
    // CREATE
    // -------------------------------------------------------
    @PostMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<VenueResponse>> createVenue(
            @Valid @RequestBody VenueRequest request) {
        VenueResponse venue = venueService.createVenue(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(venue, "Venue created successfully."));
    }

    // -------------------------------------------------------
    // UPDATE
    // -------------------------------------------------------
    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<VenueResponse>> updateVenue(
            @PathVariable int id,
            @Valid @RequestBody VenueRequest request) {
        VenueResponse venue = venueService.updateVenue(id, request);
        return ResponseEntity.ok(
                ApiResponse.ok(venue, "Venue updated successfully.")
        );
    }

    // -------------------------------------------------------
    // DELETE
    // -------------------------------------------------------
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteVenue(@PathVariable int id) {
        venueService.deleteVenue(id);
        return ResponseEntity.ok(
                ApiResponse.ok("Venue deleted successfully.")
        );
    }
}
