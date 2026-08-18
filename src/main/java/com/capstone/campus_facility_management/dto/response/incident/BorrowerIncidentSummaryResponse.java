package com.capstone.campus_facility_management.dto.response.incident;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Tóm tắt sự cố theo người mượn — dùng cho danh sách Admin (email + số sự cố).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowerIncidentSummaryResponse {

    private UUID userId;

    /** Email người mượn. */
    private String borrowerEmail;

    /** Số sự cố đã ghi nhận. */
    private long incidentCount;

    /** Tổng số lượng thiết bị liên quan đến các sự cố. */
    private long equipmentCount;

    /** Thời điểm sự cố gần nhất. */
    private OffsetDateTime lastOccurredAt;
}
