package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.statusEnum.VenueStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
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
    private VenueStatus status;
    private String qrCodeUrl;
}
