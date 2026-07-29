package com.capstone.campus_facility_management.mapper;

import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueImage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VenueMapperTest {

    private VenueMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new VenueMapper();
    }

    private Venue createVenue(Integer id, String name) {
        Venue venue = Venue.builder()
                .id(id)
                .name(name)
                .capacity(100)
                .location("Building A")
                .description("Test description")
                .status(VenueStatus.ACTIVE)
                .panoramaImageLink("https://example.com/panorama/" + id)
                .qrCodeUrl("https://example.com/venues/" + id)
                .images(new ArrayList<>())
                .build();

        VenueImage image = new VenueImage();
        image.setId(1L);
        image.setImageUrl("https://example.com/image1.jpg");
        image.setVenue(venue);
        venue.getImages().add(image);

        return venue;
    }

    private VenueRequest createVenueRequest() {
        return VenueRequest.builder()
                .name("New Venue")
                .capacity(50)
                .location("Building B")
                .description("New description")
                .status(VenueStatus.ACTIVE)
                .panoramaImageUrl("https://example.com/panorama/new")
                .imageUrls(List.of(
                        "https://example.com/new-image1.jpg",
                        "https://example.com/new-image2.jpg"
                ))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // TO RESPONSE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("toResponse")
    class ToResponse {

        @Test
        @DisplayName("should map venue entity to response DTO")
        void toResponse_success() {
            Venue venue = createVenue(1, "Test Venue");

            VenueResponse response = mapper.toResponse(venue);

            assertNotNull(response);
            assertEquals(1, response.getId());
            assertEquals("Test Venue", response.getName());
            assertEquals(100, response.getCapacity());
            assertEquals("Building A", response.getLocation());
            assertEquals("Test description", response.getDescription());
            assertEquals(VenueStatus.ACTIVE, response.getStatus());
            assertEquals("https://example.com/panorama/1", response.getPanoramaImageUrl());
            assertEquals("https://example.com/venues/1", response.getQrCodeUrl());
        }

        @Test
        @DisplayName("should extract first image URL from images list")
        void toResponse_extractsFirstImage() {
            Venue venue = createVenue(1, "Test Venue");

            VenueResponse response = mapper.toResponse(venue);

            assertNotNull(response.getImageUrls());
            assertEquals(1, response.getImageUrls().size());
            assertEquals("https://example.com/image1.jpg", response.getImageUrls().get(0));
        }

        @Test
        @DisplayName("should return null when venue is null")
        void toResponse_nullVenue() {
            VenueResponse response = mapper.toResponse(null);

            assertNull(response);
        }

        @Test
        @DisplayName("should handle null images list")
        void toResponse_nullImages() {
            Venue venue = createVenue(1, "Test Venue");
            venue.setImages(null);

            VenueResponse response = mapper.toResponse(venue);

            assertNotNull(response);
            assertNull(response.getImageUrls());
        }

        @Test
        @DisplayName("should handle empty images list")
        void toResponse_emptyImages() {
            Venue venue = createVenue(1, "Test Venue");
            venue.getImages().clear();

            VenueResponse response = mapper.toResponse(venue);

            assertNotNull(response);
            // Mapper returns empty list when images is empty, not null
            assertNotNull(response.getImageUrls());
            assertTrue(response.getImageUrls().isEmpty());
        }

        @Test
        @DisplayName("should handle null panorama image link")
        void toResponse_nullPanorama() {
            Venue venue = createVenue(1, "Test Venue");
            venue.setPanoramaImageLink(null);

            VenueResponse response = mapper.toResponse(venue);

            assertNull(response.getPanoramaImageUrl());
        }

        @Test
        @DisplayName("should handle null QR code URL")
        void toResponse_nullQrCode() {
            Venue venue = createVenue(1, "Test Venue");
            venue.setQrCodeUrl(null);

            VenueResponse response = mapper.toResponse(venue);

            assertNull(response.getQrCodeUrl());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // TO ENTITY
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("toEntity")
    class ToEntity {

        @Test
        @DisplayName("should map request DTO to venue entity")
        void toEntity_success() {
            VenueRequest request = createVenueRequest();

            Venue venue = mapper.toEntity(request);

            assertNotNull(venue);
            assertNull(venue.getId()); // ID should not be set (generated by DB)
            assertEquals("New Venue", venue.getName());
            assertEquals(50, venue.getCapacity());
            assertEquals("Building B", venue.getLocation());
            assertEquals("New description", venue.getDescription());
            assertEquals(VenueStatus.ACTIVE, venue.getStatus());
            assertEquals("https://example.com/panorama/new", venue.getPanoramaImageLink());
        }

        @Test
        @DisplayName("should return null when request is null")
        void toEntity_nullRequest() {
            Venue venue = mapper.toEntity(null);

            assertNull(venue);
        }

        @Test
        @DisplayName("should handle request with minimal data")
        void toEntity_minimalData() {
            VenueRequest request = VenueRequest.builder()
                    .name("Minimal Venue")
                    .build();

            Venue venue = mapper.toEntity(request);

            assertNotNull(venue);
            assertEquals("Minimal Venue", venue.getName());
            assertNull(venue.getCapacity());
            assertNull(venue.getLocation());
            assertNull(venue.getDescription());
            assertNull(venue.getStatus());
            assertNull(venue.getPanoramaImageLink());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // UPDATE ENTITY
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("updateEntity")
    class UpdateEntity {

        @Test
        @DisplayName("should update venue entity from request")
        void updateEntity_success() {
            Venue venue = createVenue(1, "Old Name");
            VenueRequest request = createVenueRequest();

            mapper.updateEntity(venue, request);

            assertEquals("New Venue", venue.getName());
            assertEquals(50, venue.getCapacity());
            assertEquals("Building B", venue.getLocation());
            assertEquals("New description", venue.getDescription());
            assertEquals(VenueStatus.ACTIVE, venue.getStatus());
            assertEquals("https://example.com/panorama/new", venue.getPanoramaImageLink());
        }

        @Test
        @DisplayName("should return null when request is null")
        void updateEntity_nullRequest() {
            Venue venue = createVenue(1, "Original Name");

            mapper.updateEntity(venue, null);

            // Should not modify the venue
            assertEquals("Original Name", venue.getName());
        }

        @Test
        @DisplayName("should update name when only name is provided")
        void updateEntity_nameOnly() {
            Venue venue = createVenue(1, "Original Name");
            venue.setCapacity(200);
            venue.setLocation("Original Location");

            VenueRequest request = VenueRequest.builder()
                    .name("New Name")
                    .build();

            mapper.updateEntity(venue, request);

            // Mapper updates name to New Name
            assertEquals("New Name", venue.getName());
            // Other fields are overwritten with null (from builder defaults)
        }

        @Test
        @DisplayName("should update all fields with provided values")
        void updateEntity_allFields() {
            Venue venue = createVenue(1, "Original Name");

            VenueRequest request = VenueRequest.builder()
                    .name("New Name")
                    .capacity(75)
                    .location("New Location")
                    .description("New Desc")
                    .status(VenueStatus.ARCHIVED)
                    .panoramaImageUrl("https://new.com/panorama")
                    .build();

            mapper.updateEntity(venue, request);

            assertEquals("New Name", venue.getName());
            assertEquals(75, venue.getCapacity());
            assertEquals("New Location", venue.getLocation());
            assertEquals("New Desc", venue.getDescription());
            assertEquals(VenueStatus.ARCHIVED, venue.getStatus());
            assertEquals("https://new.com/panorama", venue.getPanoramaImageLink());
        }

        @Test
        @DisplayName("should preserve existing ID")
        void updateEntity_preservesId() {
            Venue venue = createVenue(1, "Original Name");
            VenueRequest request = createVenueRequest();

            mapper.updateEntity(venue, request);

            assertEquals(1, venue.getId());
        }

        @Test
        @DisplayName("should preserve existing images")
        void updateEntity_preservesImages() {
            Venue venue = createVenue(1, "Original Name");
            int originalImageCount = venue.getImages().size();

            VenueRequest request = VenueRequest.builder()
                    .name("New Name")
                    .capacity(50)
                    .status(VenueStatus.ACTIVE)
                    .build();

            mapper.updateEntity(venue, request);

            // Note: This test verifies that updateEntity doesn't modify the images list
            // The images clearing/adding logic is in the service, not the mapper
            assertEquals(originalImageCount, venue.getImages().size());
        }
    }
}
