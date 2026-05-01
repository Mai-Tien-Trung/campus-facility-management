package com.capstone.campus_facility_management.dto.response;

import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditResponse {

    private UUID id;
    private UUID equipmentId;
    private String equipmentName;

    private int previousQty;
    private int newQty;

    /**
     * delta = newQty - previousQty.
     * Tính tại runtime, không lưu vào DB.
     * Âm: giảm số lượng | Dương: tăng | 0: không đổi
     */
    private int delta;

    private String reason;
    private String createdByName;
    private OffsetDateTime createdAt;
}
