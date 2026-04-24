package com.capstone.campus_facility_management.dto.response;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.SuperBuilder;

import java.time.OffsetDateTime;

/**
 * Response mở rộng dành cho Admin.
 * Kế thừa toàn bộ EquipmentResponse, bổ sung thêm deletedAt.
 * Dùng @SuperBuilder để @Builder hoạt động đúng với kế thừa.
 */
@Data
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
public class EquipmentAdminResponse extends EquipmentResponse {

    /**
     * null = thiết bị đang hoạt động bình thường.
     * Có giá trị = thiết bị đã bị soft delete tại thời điểm đó.
     */
    private OffsetDateTime deletedAt;
}
