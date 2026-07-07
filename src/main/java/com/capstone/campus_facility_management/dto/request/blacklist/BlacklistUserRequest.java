package com.capstone.campus_facility_management.dto.request.blacklist;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BlacklistUserRequest {
    
    @NotBlank(message = "Reason is required")
    private String reason;
    
    private OffsetDateTime expiresAt;
    
    @Builder.Default
    private Boolean isPermanent = false;
}
