package com.capstone.campus_facility_management.dto.request.blacklist;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body sent by an admin to fire a warning email to a blacklisted user.
 *
 * <p>Policy (2026-07-29): message is required and must be non-blank,
 * since the email is the only way to reach a user whose account is
 * blocked from creating new bookings or borrow requests.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarnBlacklistRequest {

    @NotBlank(message = "Message is required")
    @Size(max = 1000, message = "Message must be at most 1000 characters")
    private String message;
}
