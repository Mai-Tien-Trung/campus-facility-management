package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueRequest {
    private Integer id;
    private String name;
    private Integer capacity;
    private String location;
    private String description;
    private String mediaUrl;
    private String status;
    private String qrCodeUrl;
}
