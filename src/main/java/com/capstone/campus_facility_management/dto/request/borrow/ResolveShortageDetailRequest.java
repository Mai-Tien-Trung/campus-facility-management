package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResolveShortageDetailRequest {

    @NotBlank(message = "Admin note is required.")
    private String adminNote;
}
