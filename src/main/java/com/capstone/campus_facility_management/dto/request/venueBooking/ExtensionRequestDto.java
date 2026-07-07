package com.capstone.campus_facility_management.dto.request.venueBooking;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExtensionRequestDto {
    
    @NotNull(message = "New end time is required")
    private OffsetDateTime newEndTime;
    
    private String reason;
}
