package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueImage;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.mapper.VenueMapper;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.implement.VenueServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueServiceImplTest {

    @Mock private VenueRepository venueRepository;
    @Mock private VenueMapper venueMapper;

    private VenueServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VenueServiceImpl();
        ReflectionTestUtils.setField(service, "venueRepository", venueRepository);
        ReflectionTestUtils.setField(service, "venueMapper", venueMapper);
        ReflectionTestUtils.setField(service, "frontendBaseUrl", "https://example.com/venues/");
        SecurityContextHolder.clearContext();
    }

    private Venue createVenue(Integer id, String name, VenueStatus status) {
        Venue venue = Venue.builder()
                .id(id)
                .name(name)
                .status(status)
                .capacity(50)
                .location("Building A")
                .images(new ArrayList<>())
                .build();
        return venue;
    }

    private VenueRequest createVenueRequest() {
        return VenueRequest.builder()
                .name("New Venue")
                .capacity(100)
                .location("Building B")
                .description("A new venue")
                .status(VenueStatus.ACTIVE)
                .imageUrls(List.of("https://example.com/image1.jpg"))
                .build();
    }

    private void setAdminAuthentication() {
        TestingAuthenticationToken auth = new TestingAuthenticationToken(
                "admin@test.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void setUserAuthentication() {
        TestingAuthenticationToken auth = new TestingAuthenticationToken(
                "user@test.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ═══════════════════════════════════════════════════════════════════
    // CREATE VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("createVenue")
    class CreateVenue {

        @Test
        @DisplayName("should create venue with QR code URL")
        void createVenue_success() {
            VenueRequest request = createVenueRequest();
            Venue savedVenue = createVenue(1, "New Venue", VenueStatus.ACTIVE);
            VenueResponse expectedResponse = VenueResponse.builder()
                    .id(1)
                    .name("New Venue")
                    .qrCodeUrl("https://example.com/venues/1")
                    .build();

            when(venueMapper.toEntity(request)).thenReturn(savedVenue);
            when(venueRepository.save(any())).thenReturn(savedVenue);
            when(venueMapper.toResponse(savedVenue)).thenReturn(expectedResponse);

            VenueResponse result = service.createVenue(request);

            assertNotNull(result);
            assertEquals(1, result.getId());
            verify(venueRepository, times(2)).save(any());
            assertEquals("https://example.com/venues/1", savedVenue.getQrCodeUrl());
        }

        @Test
        @DisplayName("should create venue without images")
        void createVenue_noImages() {
            VenueRequest request = VenueRequest.builder()
                    .name("Venue Without Images")
                    .capacity(50)
                    .status(VenueStatus.ACTIVE)
                    .build();

            Venue savedVenue = createVenue(2, "Venue Without Images", VenueStatus.ACTIVE);
            // Set images to null explicitly
            savedVenue.setImages(null);
            VenueResponse expectedResponse = VenueResponse.builder().id(2).name("Venue Without Images").build();

            when(venueMapper.toEntity(request)).thenReturn(savedVenue);
            when(venueRepository.save(any())).thenReturn(savedVenue);
            when(venueMapper.toResponse(savedVenue)).thenReturn(expectedResponse);

            VenueResponse result = service.createVenue(request);

            assertNotNull(result);
            // images should remain null when imageUrls is not provided
            assertNull(savedVenue.getImages());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET VENUE BY ID
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getVenueById")
    class GetVenueById {

        @Test
        @DisplayName("should return venue for admin")
        void getVenueById_admin() {
            setAdminAuthentication();
            Venue venue = createVenue(1, "Admin Venue", VenueStatus.CLOSE);
            VenueResponse expectedResponse = VenueResponse.builder().id(1).name("Admin Venue").status(VenueStatus.CLOSE).build();

            when(venueRepository.findById(1)).thenReturn(Optional.of(venue));
            when(venueMapper.toResponse(venue)).thenReturn(expectedResponse);

            VenueResponse result = service.getVenueById(1);

            assertNotNull(result);
            assertEquals(VenueStatus.CLOSE, result.getStatus());
        }

        @Test
        @DisplayName("should return venue for user with active status")
        void getVenueById_userActive() {
            setUserAuthentication();
            Venue venue = createVenue(1, "Active Venue", VenueStatus.ACTIVE);
            VenueResponse expectedResponse = VenueResponse.builder().id(1).name("Active Venue").status(VenueStatus.ACTIVE).build();

            when(venueRepository.findById(1)).thenReturn(Optional.of(venue));
            when(venueMapper.toResponse(venue)).thenReturn(expectedResponse);

            VenueResponse result = service.getVenueById(1);

            assertNotNull(result);
        }

        @Test
        @DisplayName("should throw when venue not found")
        void getVenueById_notFound() {
            setUserAuthentication();
            when(venueRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.getVenueById(999));
        }

        @Test
        @DisplayName("should throw for non-admin when venue is CLOSE")
        void getVenueById_closeForUser() {
            setUserAuthentication();
            Venue venue = createVenue(1, "Closed Venue", VenueStatus.CLOSE);

            when(venueRepository.findById(1)).thenReturn(Optional.of(venue));

            assertThrows(ResourceNotFoundException.class,
                    () -> service.getVenueById(1));
        }

        @Test
        @DisplayName("should throw for non-admin when venue is ARCHIVED")
        void getVenueById_archivedForUser() {
            setUserAuthentication();
            Venue venue = createVenue(1, "Archived Venue", VenueStatus.ARCHIVED);

            when(venueRepository.findById(1)).thenReturn(Optional.of(venue));

            assertThrows(ResourceNotFoundException.class,
                    () -> service.getVenueById(1));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // UPDATE VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("updateVenue")
    class UpdateVenue {

        @Test
        @DisplayName("should update venue successfully")
        void updateVenue_success() {
            Venue existingVenue = createVenue(1, "Old Name", VenueStatus.ACTIVE);
            VenueRequest request = createVenueRequest();
            VenueResponse expectedResponse = VenueResponse.builder().id(1).name("New Venue").build();

            when(venueRepository.findById(1)).thenReturn(Optional.of(existingVenue));
            when(venueRepository.save(any())).thenReturn(existingVenue);
            when(venueMapper.toResponse(existingVenue)).thenReturn(expectedResponse);

            VenueResponse result = service.updateVenue(1, request);

            assertNotNull(result);
            verify(venueMapper).updateEntity(existingVenue, request);
            verify(venueRepository).save(existingVenue);
        }

        @Test
        @DisplayName("should update venue images")
        void updateVenue_updateImages() {
            Venue existingVenue = createVenue(1, "Venue", VenueStatus.ACTIVE);
            VenueRequest request = createVenueRequest();
            VenueResponse expectedResponse = VenueResponse.builder().id(1).build();

            when(venueRepository.findById(1)).thenReturn(Optional.of(existingVenue));
            when(venueRepository.save(any())).thenReturn(existingVenue);
            when(venueMapper.toResponse(existingVenue)).thenReturn(expectedResponse);

            service.updateVenue(1, request);

            assertNotNull(existingVenue.getImages());
            assertEquals(1, existingVenue.getImages().size());
        }

        @Test
        @DisplayName("should clear images when request has no images")
        void updateVenue_clearImages() {
            Venue existingVenue = createVenue(1, "Venue", VenueStatus.ACTIVE);
            existingVenue.getImages().add(new VenueImage());

            VenueRequest request = VenueRequest.builder()
                    .name("Updated")
                    .capacity(50)
                    .status(VenueStatus.ACTIVE)
                    .build();

            VenueResponse expectedResponse = VenueResponse.builder().id(1).build();

            when(venueRepository.findById(1)).thenReturn(Optional.of(existingVenue));
            when(venueRepository.save(any())).thenReturn(existingVenue);
            when(venueMapper.toResponse(existingVenue)).thenReturn(expectedResponse);

            service.updateVenue(1, request);

            assertTrue(existingVenue.getImages().isEmpty());
        }

        @Test
        @DisplayName("should throw when venue not found")
        void updateVenue_notFound() {
            when(venueRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.updateVenue(999, createVenueRequest()));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // DELETE VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("deleteVenue")
    class DeleteVenue {

        @Test
        @DisplayName("should delete venue successfully")
        void deleteVenue_success() {
            when(venueRepository.existsById(1)).thenReturn(true);

            service.deleteVenue(1);

            verify(venueRepository).deleteById(1);
        }

        @Test
        @DisplayName("should throw when venue not found")
        void deleteVenue_notFound() {
            when(venueRepository.existsById(999)).thenReturn(false);

            assertThrows(ResourceNotFoundException.class,
                    () -> service.deleteVenue(999));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ALL VENUES
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getAllVenues")
    class GetAllVenues {

        @Test
        @DisplayName("should return all venues for admin")
        void getAllVenues_admin() {
            setAdminAuthentication();
            Venue venue1 = createVenue(1, "Venue 1", VenueStatus.ACTIVE);
            Venue venue2 = createVenue(2, "Venue 2", VenueStatus.CLOSE);

            VenueResponse[] responses = {
                    VenueResponse.builder().id(1).name("Venue 1").build(),
                    VenueResponse.builder().id(2).name("Venue 2").build()
            };

            when(venueRepository.findAll()).thenReturn(List.of(venue1, venue2));
            when(venueMapper.toResponse(venue1)).thenReturn(responses[0]);
            when(venueMapper.toResponse(venue2)).thenReturn(responses[1]);

            VenueResponse[] result = service.getAllVenues();

            assertEquals(2, result.length);
            verify(venueRepository).findAll();
        }

        @Test
        @DisplayName("should return only active and maintenance venues for user")
        void getAllVenues_user() {
            setUserAuthentication();
            Venue activeVenue = createVenue(1, "Active", VenueStatus.ACTIVE);
            Venue maintenanceVenue = createVenue(2, "Maintenance", VenueStatus.MAINTENANCE);

            VenueResponse[] responses = {
                    VenueResponse.builder().id(1).name("Active").build(),
                    VenueResponse.builder().id(2).name("Maintenance").build()
            };

            when(venueRepository.findByStatusIn(List.of(VenueStatus.ACTIVE, VenueStatus.MAINTENANCE)))
                    .thenReturn(List.of(activeVenue, maintenanceVenue));
            when(venueMapper.toResponse(activeVenue)).thenReturn(responses[0]);
            when(venueMapper.toResponse(maintenanceVenue)).thenReturn(responses[1]);

            VenueResponse[] result = service.getAllVenues();

            assertEquals(2, result.length);
            verify(venueRepository).findByStatusIn(List.of(VenueStatus.ACTIVE, VenueStatus.MAINTENANCE));
        }

        @Test
        @DisplayName("should return empty array when no venues")
        void getAllVenues_empty() {
            setUserAuthentication();

            when(venueRepository.findByStatusIn(any())).thenReturn(List.of());

            VenueResponse[] result = service.getAllVenues();

            assertEquals(0, result.length);
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET PANORAMA IMAGE LINK
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getPanoramaImageLinkById")
    class GetPanoramaImageLinkById {

        @Test
        @DisplayName("should return panorama link")
        void getPanoramaImageLinkById_success() {
            Venue venue = createVenue(1, "Venue", VenueStatus.ACTIVE);
            venue.setPanoramaImageLink("https://example.com/panorama/1");

            when(venueRepository.findById(1)).thenReturn(Optional.of(venue));

            String result = service.getPanoramaImageLinkById(1);

            assertEquals("https://example.com/panorama/1", result);
        }

        @Test
        @DisplayName("should throw when venue not found")
        void getPanoramaImageLinkById_notFound() {
            when(venueRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.getPanoramaImageLinkById(999));
        }
    }
}
