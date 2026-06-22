package com.capstone.campus_facility_management.dto.response.penalty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PenaltyResponse {
    private UUID id;
    private UUID userId;
    private String userEmail;
    private Integer bookingId;
    private Integer tokensDeducted;
    private String reason;
    private Instant expiresAt;
    private Boolean isRestored;
    private Instant restoredAt;
    private OffsetDateTime createdAt;
}