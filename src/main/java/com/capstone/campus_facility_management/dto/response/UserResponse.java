package com.capstone.campus_facility_management.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserResponse {
    private String id;
    private String email;
    private String fullName;
    private String avatarUrl;
    private String phoneNumber;
    private String role;
    private boolean isActive;
    private boolean mustChangePassword;
    private OffsetDateTime createdAt;
    private Integer credibilityTokens;
}
