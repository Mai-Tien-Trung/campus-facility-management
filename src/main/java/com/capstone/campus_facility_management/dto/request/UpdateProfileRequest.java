package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProfileRequest {

    @Size(max = 100, message = "Full name must not exceed 100 characters.")
    private String fullName;

    @Size(max = 30, message = "Phone number must not exceed 30 characters.")
    @Pattern(
            regexp = "^$|^[0-9+()\\-\\s.]{7,30}$",
            message = "Phone number contains invalid characters."
    )
    private String phoneNumber;
}
