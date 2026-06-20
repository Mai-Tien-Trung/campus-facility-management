package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.venue.VenueRequest;
import com.capstone.campus_facility_management.dto.response.VenueResponse;

public interface VenueService {
    VenueResponse createVenue (VenueRequest request);
    VenueResponse getVenueById (int id);
    VenueResponse updateVenue (int id, VenueRequest request);
    void deleteVenue (int id);
    VenueResponse[] getAllVenues();
    //get panorama image link by id
    String getPanoramaImageLinkById(int id);

}
