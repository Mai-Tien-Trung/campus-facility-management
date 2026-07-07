package com.capstone.campus_facility_management.dto.response.venueBooking;

import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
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
public class ExtensionRequestResponse {
    private UUID id;
    private Integer bookingId;
    private String eventName;
    private UUID userId;
    private String userEmail;
    private OffsetDateTime originalEndTime;
    private OffsetDateTime newEndTime;
    private String reason;
    private BookingExtensionRequest.ExtensionStatus status;

    // ─── Audit fields (populated only after admin decision) ─────────────────
    /** Admin's free-form note attached to the decision. */
    private String adminNote;
    /** Timestamp the decision was made (null while PENDING). */
    private Instant decidedAt;
    /** Admin user id who decided (null while PENDING). */
    private UUID decidedBy;
    /** Original submission timestamp. */
    private OffsetDateTime createdAt;
}
