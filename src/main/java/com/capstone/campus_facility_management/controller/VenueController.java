package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.service.CloudinaryService;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.service.VenueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/venues")
@RequiredArgsConstructor
public class VenueController {

    private final VenueService venueService;
    private final VenueBookingService venueBookingService;
    private final CloudinaryService cloudinaryService;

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
    // GET SCHEDULE — lịch đặt phòng trong khoảng thời gian (mới bổ sung 2026-06-08)
    // -------------------------------------------------------

    /**
     * Lấy lịch đặt phòng (chỉ status=CONFIRMED) của 1 venue trong khoảng [from, to].
     * Dùng cho trang chi tiết phòng — hiển thị các khung giờ đã được book.
     *
     * <p>Query params (bắt buộc):
     * <ul>
     *   <li>{@code from} — ISO-8601 instant (vd: 2026-06-08T00:00:00Z)</li>
     *   <li>{@code to}   — ISO-8601 instant (vd: 2026-06-15T23:59:59Z)</li>
     * </ul>
     * </p>
     */
    @GetMapping("/{id}/schedule")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<VenueBookingResponse>>> getVenueSchedule(
            @PathVariable int id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        List<VenueBookingResponse> schedule = venueBookingService.getVenueSchedule(id, from, to);
        return ResponseEntity.ok(
                ApiResponse.ok(schedule, "Venue schedule retrieved successfully.")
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

    // -------------------------------------------------------
    // UPLOAD IMAGE — admin uploads a venue image to Cloudinary
    // and receives the secure URL to use in VenueRequest.imageUrls
    // -------------------------------------------------------
    /**
     * Upload a venue image (any image/*, max 20MB).
     * Returns the Cloudinary URL which the FE can then attach to the venue form.
     *
     * <p>Content-Type: multipart/form-data
     * <br>Form field: "file" (image/*)
     */
    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> uploadVenueImage(
            @RequestParam("file") MultipartFile file) {
        String imageUrl = cloudinaryService.uploadFile(file, "venues");
        return ResponseEntity.ok(
                ApiResponse.ok(Map.of("imageUrl", imageUrl), "Image uploaded successfully.")
        );
    }
}
