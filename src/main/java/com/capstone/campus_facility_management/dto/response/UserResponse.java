package com.capstone.campus_facility_management.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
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
    private boolean isSuperAdmin;
    private boolean isActive;
    private boolean mustChangePassword;
    private OffsetDateTime createdAt;
    private Integer credibilityTokens;

    @JsonProperty("isSuperAdmin")
    public boolean isSuperAdmin() {
        return isSuperAdmin;
    }
}
