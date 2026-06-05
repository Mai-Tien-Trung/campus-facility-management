package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueBookingResponse {
    private Integer id;
    private Integer venueId;
    private String venueName;
    private String email;
    private Instant startTime;
    private Instant endTime;
    private VenueBookingStatus status;
    private VenueCheckInStatus checkInStatus;
    private Instant createdAt;
}