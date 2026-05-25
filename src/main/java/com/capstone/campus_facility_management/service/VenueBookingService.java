package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;

public interface VenueBookingService {
    VenueBookingResponse createBooking(String email, VenueBookingCreateRequest request);
}