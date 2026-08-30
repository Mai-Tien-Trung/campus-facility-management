package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class CreateUserRequest {

    @NotBlank(message = "Email is required.")
    @Email(message = "Invalid email format.")
    @Pattern(
            regexp = "^[a-zA-Z0-9._%+\\-]+@(fe|fpt)\\.edu\\.vn$",
            message = "Email must end with @fe.edu.vn or @fpt.edu.vn"
    )
    private String email;

    @Pattern(
            regexp = "(?i)^(USER|ADMIN)$",
            message = "Role must be USER or ADMIN."
    )
    private String role = "USER";

    /** Chỉ được true khi role là ADMIN. */
    private Boolean isSuperAdmin = false;
}
