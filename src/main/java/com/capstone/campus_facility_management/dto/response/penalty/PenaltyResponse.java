package com.capstone.campus_facility_management.dto.response.penalty;

import com.capstone.campus_facility_management.dto.request.penalty.PenaltyType;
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
    /**
     * Nguồn gốc vi phạm — VENUE (đặt sảnh) hay BORROW (mượn thiết bị).
     *
     * <p>Thêm 18/08/2026. Trước đó FE phải tự suy ra bằng cách xem
     * {@code bookingId} có null không, nhưng vi phạm do admin trừ tay luôn có
     * {@code bookingId = null} ở CẢ HAI loại nên cách suy đó sai với mọi bản ghi
     * ADMIN_DEDUCT thuộc nhóm thiết bị.</p>
     */
    private PenaltyType type;

    /** Chỉ có với vi phạm đặt sảnh gắn booking cụ thể; luôn null với vi phạm thiết bị. */
    private Integer bookingId;
    private Integer tokensDeducted;
    private String reason;
    private Instant expiresAt;
    private Boolean isRestored;
    private Instant restoredAt;
    private OffsetDateTime createdAt;
}