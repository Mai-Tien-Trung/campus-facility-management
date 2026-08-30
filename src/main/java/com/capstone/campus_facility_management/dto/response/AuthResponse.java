package com.capstone.campus_facility_management.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponse {
    private String accessToken;
    private String refreshToken;  // null when scope = onboarding
    private String scope;         // "onboarding" or "full"
    private String userId;
    private String email;
    private String fullName;
    private String role;
    private boolean isSuperAdmin;

    @JsonProperty("isSuperAdmin")
    public boolean isSuperAdmin() {
        return isSuperAdmin;
    }
}
