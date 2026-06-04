package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;

import java.util.List;

public interface VenueBookingService {
    VenueBookingResponse createBooking(String email, VenueBookingCreateRequest request);
    List<VenueBookingResponse> getActiveBookings();
    VenueBookingResponse checkoutBooking(String email, Integer bookingId);
    List<VenueBookingResponse> getAllBookingSessions();
}