package com.capstone.campus_facility_management.mapper;

import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.VenueResponse;
import com.capstone.campus_facility_management.entity.Venue;
import org.springframework.stereotype.Component;

@Component
public class VenueMapper {

    /**
     * Convert Venue entity → VenueResponse DTO
     */
    public VenueResponse toResponse(Venue venue) {
        if (venue == null) return null;
        return VenueResponse.builder()
                .id(venue.getId())
                .name(venue.getName())
                .capacity(venue.getCapacity())
                .location(venue.getLocation())
                .description(venue.getDescription())
                .imageUrls(venue.getImages() != null ? venue.getImages().stream().map(com.capstone.campus_facility_management.entity.VenueImage::getImageUrl).toList() : null)
                .panoramaImageUrl(venue.getPanoramaImageLink())
                .status(venue.getStatus())
                .qrCodeUrl(venue.getQrCodeUrl())
                .build();
    }

    /**
     * Convert VenueRequest DTO → Venue entity (for create)
     */
    public Venue toEntity(VenueRequest request) {
        if (request == null) return null;
        return Venue.builder()
                .name(request.getName())
                .capacity(request.getCapacity())
                .location(request.getLocation())
                .description(request.getDescription())
                .panoramaImageLink(request.getPanoramaImageUrl())
                .status(request.getStatus())
                .build();
    }

    /**
     * Update an existing Venue entity from a VenueRequest DTO (for update)
     */
    public void updateEntity(Venue venue, VenueRequest request) {
        if (request == null) return;
        venue.setName(request.getName());
        venue.setCapacity(request.getCapacity());
        venue.setLocation(request.getLocation());
        venue.setDescription(request.getDescription());
        venue.setPanoramaImageLink(request.getPanoramaImageUrl());
        venue.setStatus(request.getStatus());
    }
}
