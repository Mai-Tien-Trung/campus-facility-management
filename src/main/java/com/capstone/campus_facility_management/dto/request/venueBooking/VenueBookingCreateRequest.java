package com.capstone.campus_facility_management.dto.request.venueBooking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueBookingCreateRequest {
    private Integer venueId;
    private Instant startTime;
    private Instant endTime;
    private String eventName;
}