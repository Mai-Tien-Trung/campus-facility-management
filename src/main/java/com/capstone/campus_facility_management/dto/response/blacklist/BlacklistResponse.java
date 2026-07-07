package com.capstone.campus_facility_management.dto.response.blacklist;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BlacklistResponse {
    private UUID id;
    private UUID userId;
    private String userEmail;
    private String userFullName;
    private String reason;
    private UUID blacklistedBy;
    private OffsetDateTime expiresAt;
    private Boolean isPermanent;
    private Boolean isBlacklisted;
    private OffsetDateTime createdAt;
}
