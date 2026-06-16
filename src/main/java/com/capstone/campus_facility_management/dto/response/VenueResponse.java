package com.capstone.campus_facility_management.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

import com.capstone.campus_facility_management.common.enums.VenueStatus;
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueResponse {
    private Integer id;
    private String name;
    private Integer capacity;
    private String location;
    private String description;
    private List<String> imageUrls;
    private String panoramaImageUrl;
    private VenueStatus status;
    private String qrCodeUrl;
}
