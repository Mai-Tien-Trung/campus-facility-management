package com.capstone.campus_facility_management.dto.request.venue;

import com.capstone.campus_facility_management.common.enums.VenueStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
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
    private List<String> imageUrls;
    private String panoramaImageUrl;
    private VenueStatus status;
}
