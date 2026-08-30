package com.capstone.campus_facility_management.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

    /**
     * Trường tương thích ngược, không nhận từ JSON và không được service sử dụng.
     * Mọi Admin tạo qua API đều là Sub Admin.
     */
    @JsonIgnore
    private Boolean isSuperAdmin = false;
}
