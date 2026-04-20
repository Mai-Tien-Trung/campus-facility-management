package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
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
    private String mediaUrl;
    private String status;
    private String qrCodeUrl;
}
