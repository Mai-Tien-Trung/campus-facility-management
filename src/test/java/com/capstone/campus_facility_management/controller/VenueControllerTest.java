package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.service.CloudinaryService;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.service.VenueService;
import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueControllerTest {

    @Mock private VenueService venueService;
    @Mock private VenueBookingService venueBookingService;
    @Mock private CloudinaryService cloudinaryService;

    private VenueController controller;

    private static final int VENUE_ID = 1;

    @BeforeEach
    void setUp() {
        controller = new VenueController(venueService, venueBookingService, cloudinaryService);
    }

    private VenueResponse sampleVenueResponse() {
        return VenueResponse.builder()
                .id(VENUE_ID)
                .name("Room A1")
                .capacity(50)
                .location("Building A")
                .description("A meeting room")
                .build();
    }

    private VenueBookingResponse sampleBookingResponse() {
        return VenueBookingResponse.builder()
                .id(100)
                .venueId(VENUE_ID)
                .venueName("Room A1")
                .eventName("Test Event")
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ALL VENUES
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /")
    class GetAllVenues {

        @Test
        @DisplayName("should return all venues")
        void getAllVenues_success() {
            when(venueService.getAllVenues())
                    .thenReturn(new VenueResponse[]{sampleVenueResponse()});

            ResponseEntity<ApiResponse<VenueResponse[]>> response = controller.getAllVenues();

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venues retrieved successfully.", response.getBody().getMessage());
            assertEquals(1, response.getBody().getData().length);
        }

        @Test
        @DisplayName("should return empty array when no venues")
        void getAllVenues_empty() {
            when(venueService.getAllVenues()).thenReturn(new VenueResponse[]{});

            ResponseEntity<ApiResponse<VenueResponse[]>> response = controller.getAllVenues();

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals(0, response.getBody().getData().length);
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET VENUE BY ID
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /{id}")
    class GetVenueById {

        @Test
        @DisplayName("should return venue by id")
        void getVenueById_success() {
            when(venueService.getVenueById(VENUE_ID)).thenReturn(sampleVenueResponse());

            ResponseEntity<ApiResponse<VenueResponse>> response = controller.getVenueById(VENUE_ID);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue retrieved successfully.", response.getBody().getMessage());
            assertEquals("Room A1", response.getBody().getData().getName());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET VENUE SCHEDULE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /{id}/schedule")
    class GetVenueSchedule {

        @Test
        @DisplayName("should return venue schedule")
        void getVenueSchedule_success() {
            Instant from = Instant.parse("2026-07-28T00:00:00Z");
            Instant to = Instant.parse("2026-07-30T00:00:00Z");

            when(venueBookingService.getVenueSchedule(VENUE_ID, from, to))
                    .thenReturn(List.of(sampleBookingResponse()));

            ResponseEntity<ApiResponse<List<VenueBookingResponse>>> response =
                    controller.getVenueSchedule(VENUE_ID, from, to);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue schedule retrieved successfully.", response.getBody().getMessage());
            assertEquals(1, response.getBody().getData().size());
        }

        @Test
        @DisplayName("should return empty schedule")
        void getVenueSchedule_empty() {
            Instant from = Instant.parse("2026-07-28T00:00:00Z");
            Instant to = Instant.parse("2026-07-30T00:00:00Z");

            when(venueBookingService.getVenueSchedule(VENUE_ID, from, to))
                    .thenReturn(List.of());

            ResponseEntity<ApiResponse<List<VenueBookingResponse>>> response =
                    controller.getVenueSchedule(VENUE_ID, from, to);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals(0, response.getBody().getData().size());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CREATE VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("POST /")
    class CreateVenue {

        @Test
        @DisplayName("should create venue successfully")
        void createVenue_success() {
            VenueRequest request = VenueRequest.builder()
                    .name("New Room")
                    .capacity(30)
                    .location("Building B")
                    .build();

            when(venueService.createVenue(any())).thenReturn(sampleVenueResponse());

            ResponseEntity<ApiResponse<VenueResponse>> response = controller.createVenue(request);

            assertEquals(HttpStatus.CREATED, response.getStatusCode());
            assertEquals("Venue created successfully.", response.getBody().getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // UPDATE VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("PATCH /{id}")
    class UpdateVenue {

        @Test
        @DisplayName("should update venue successfully")
        void updateVenue_success() {
            VenueRequest request = VenueRequest.builder()
                    .name("Updated Room")
                    .capacity(60)
                    .location("Building C")
                    .build();

            VenueResponse updated = sampleVenueResponse();
            updated.setName("Updated Room");
            updated.setCapacity(60);

            when(venueService.updateVenue(eq(VENUE_ID), any())).thenReturn(updated);

            ResponseEntity<ApiResponse<VenueResponse>> response =
                    controller.updateVenue(VENUE_ID, request);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue updated successfully.", response.getBody().getMessage());
            assertEquals("Updated Room", response.getBody().getData().getName());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // DELETE VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("DELETE /{id}")
    class DeleteVenue {

        @Test
        @DisplayName("should delete venue successfully")
        void deleteVenue_success() {
            doNothing().when(venueService).deleteVenue(VENUE_ID);

            ResponseEntity<ApiResponse<Void>> response = controller.deleteVenue(VENUE_ID);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue deleted successfully.", response.getBody().getMessage());
            verify(venueService).deleteVenue(VENUE_ID);
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // UPLOAD IMAGE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("POST /upload-image")
    class UploadImage {

        @Test
        @DisplayName("should upload image successfully")
        void uploadImage_success() {
            MockMultipartFile file = new MockMultipartFile(
                    "file",
                    "test-image.jpg",
                    "image/jpeg",
                    "test image content".getBytes()
            );

            when(cloudinaryService.uploadFile(any(MultipartFile.class), eq("venues")))
                    .thenReturn("https://cloudinary.com/test-image.jpg");

            ResponseEntity<ApiResponse<java.util.Map<String, String>>> response =
                    controller.uploadVenueImage(file);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Image uploaded successfully.", response.getBody().getMessage());
            assertEquals("https://cloudinary.com/test-image.jpg",
                    response.getBody().getData().get("imageUrl"));
        }
    }
}
