package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.mapper.VenueMapper;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.VenueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.ArrayList;
import com.capstone.campus_facility_management.entity.VenueImage;

@Service
@RequiredArgsConstructor
@Slf4j
public class VenueServiceImpl implements VenueService {
    @Autowired
    private  VenueRepository venueRepository;
    @Autowired
    private  VenueMapper venueMapper;

    @Value("${app.frontend.venue-base-url}")
    private String frontendBaseUrl;

    // -------------------------------------------------------
    // CREATE
    // -------------------------------------------------------
    @Override
    @Transactional
    public VenueResponse createVenue(VenueRequest request) {
        Venue venue = venueMapper.toEntity(request);

        if (request.getImageUrls() != null) {
            List<VenueImage> images = request.getImageUrls().stream()
                    .map(url -> {
                        VenueImage img = new VenueImage();
                        img.setImageUrl(url);
                        img.setVenue(venue);
                        return img;
                    }).toList();
            venue.setImages(images);
        }

        // 1. Save first to let PostgreSQL generate the ID
        Venue savedVenue = venueRepository.save(venue);

        // 2. Construct the target URL using the injected property
        String targetUrl = frontendBaseUrl + savedVenue.getId();
        savedVenue.setQrCodeUrl(targetUrl);

        // 3. Save again to update the QR Code URL
        savedVenue = venueRepository.save(savedVenue);

        log.info("Created venue with id: {} and QR URL: {}", savedVenue.getId(), savedVenue.getQrCodeUrl());
        return venueMapper.toResponse(savedVenue);
    }

    // -------------------------------------------------------
    // GET BY ID
    // -------------------------------------------------------
    @Override
    public VenueResponse getVenueById(int id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + id));
        if (!isCurrentUserAdmin()
                && (venue.getStatus() == VenueStatus.CLOSE || venue.getStatus() == VenueStatus.ARCHIVED)) {
            throw new ResourceNotFoundException("Venue not found with id: " + id);
        }
        return venueMapper.toResponse(venue);
    }

    // -------------------------------------------------------
    // UPDATE
    // -------------------------------------------------------
    @Override
    @Transactional
    public VenueResponse updateVenue(int id, VenueRequest request) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + id));
        venueMapper.updateEntity(venue, request);

        if (venue.getImages() != null) {
            venue.getImages().clear();
        } else {
            venue.setImages(new ArrayList<>());
        }

        if (request.getImageUrls() != null) {
            List<VenueImage> newImages = request.getImageUrls().stream()
                    .map(url -> {
                        VenueImage img = new VenueImage();
                        img.setImageUrl(url);
                        img.setVenue(venue);
                        return img;
                    }).toList();
            venue.getImages().addAll(newImages);
        }
        Venue updated = venueRepository.save(venue);
        log.info("Updated venue with id: {}", id);
        return venueMapper.toResponse(updated);
    }

    // -------------------------------------------------------
    // DELETE
    // -------------------------------------------------------
    @Override
    @Transactional
    public void deleteVenue(int id) {
        if (!venueRepository.existsById(id)) {
            throw new ResourceNotFoundException("Venue not found with id: " + id);
        }
        venueRepository.deleteById(id);
        log.info("Deleted venue with id: {}", id);
    }

    // -------------------------------------------------------
    // GET ALL
    // -------------------------------------------------------
    @Override
    public VenueResponse[] getAllVenues() {
        List<Venue> venues;

        if (isCurrentUserAdmin()) {
            // Admin: return all venues for management
            venues = venueRepository.findAll();
        } else {
            // User: only return ACTIVE + MAINTENANCE
            venues = venueRepository.findByStatusIn(
                    List.of(VenueStatus.ACTIVE, VenueStatus.MAINTENANCE));
        }

        return venues.stream()
                .map(venueMapper::toResponse)
                .toArray(VenueResponse[]::new);
    }

    //Get panorama image link by id
    @Override
    public String getPanoramaImageLinkById(int id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + id));
        return venue.getPanoramaImageLink();
    }

    /**
     * Check if the current user has ADMIN role.
     */
    private boolean isCurrentUserAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ADMIN".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
