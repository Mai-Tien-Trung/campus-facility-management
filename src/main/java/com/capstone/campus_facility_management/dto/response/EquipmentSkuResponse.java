package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class EquipmentSkuResponse {
    private UUID id;
    private String skuCode;
    private SkuStatus status;
    private String notes;
    private OffsetDateTime updatedAt;

    /** Ngày hết hạn bảo hành — null nếu chưa có thông tin */
    private OffsetDateTime warrantyExpiresAt;

    /** Ngày bắt đầu bảo hành (ngày mua) — null nếu chưa có thông tin */
    private OffsetDateTime warrantyStartedAt;

    private UUID batchId;
    private String batchCode;

    /** Số hợp đồng mua bán của lô nhập — lấy từ import_batches.contract_number */
    private String contractNumber;
}
