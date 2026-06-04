package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.VenueBookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/venue-bookings")
@RequiredArgsConstructor
public class VenueBookingController {

    private final VenueBookingService venueBookingService;

    @PostMapping("/create")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> createBooking(
            @Valid @RequestBody VenueBookingCreateRequest request,
            Authentication authentication
    ) {
        String email = authentication.getName();

        VenueBookingResponse response = venueBookingService.createBooking(email, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Venue booking confirmed successfully."));
    }
    @GetMapping("/active")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getActiveBookings() {
        return ResponseEntity.ok(
                ApiResponse.ok(venueBookingService.getActiveBookings(), "Active venue bookings retrieved successfully.")
        );
    }
    @PostMapping("/{id}/checkout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<VenueBookingResponse>> checkoutBooking(
            @PathVariable("id") Integer id,
            Authentication authentication
    ) {
        String email = authentication.getName();

        VenueBookingResponse response = venueBookingService.checkoutBooking(email, id);
        return ResponseEntity.ok(ApiResponse.ok(response, "Venue booking checked out successfully."));
    }
    @GetMapping("/sessions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getAllBookingSessions() {
        return ResponseEntity.ok(
                ApiResponse.ok(venueBookingService.getAllBookingSessions(), "All booking sessions retrieved successfully.")
        );
    }
}