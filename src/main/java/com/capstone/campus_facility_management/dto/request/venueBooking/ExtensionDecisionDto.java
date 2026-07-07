package com.capstone.campus_facility_management.dto.request.venueBooking;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExtensionDecisionDto {
    
    @NotBlank(message = "Decision note is required")
    private String note;
}
