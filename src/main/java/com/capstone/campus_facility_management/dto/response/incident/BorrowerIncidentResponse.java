package com.capstone.campus_facility_management.dto.response.incident;

import com.capstone.campus_facility_management.common.enums.BorrowerIncidentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Response DTO cho lịch sử sự cố của người mượn.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowerIncidentResponse {

    private UUID id;

    /** ID người mượn. */
    private UUID userId;

    /** Email người mượn (denormalized). */
    private String borrowerEmail;

    /** ID đơn mượn liên quan. */
    private UUID borrowRequestId;

    /** Tên sự kiện / mục đích mượn của đơn (denormalized). */
    private String eventPurpose;

    /** ID dòng thiết bị trong đơn mượn (nullable). */
    private UUID borrowRequestDetailId;

    /** ID thiết bị liên quan (nullable). */
    private UUID equipmentId;

    /** Tên thiết bị (denormalized, nullable). */
    private String equipmentName;

    /** ID SKU cụ thể (nullable, chỉ BY_SERIAL). */
    private UUID skuId;

    /** Mã SKU (denormalized, nullable). */
    private String skuCode;

    /** Loại sự cố. */
    private BorrowerIncidentType type;

    /** Số lượng thiết bị liên quan. */
    private int quantity;

    /** Mô tả chi tiết sự cố. */
    private String description;

    /** Thời điểm sự cố xảy ra (theo nghĩa nghiệp vụ). */
    private OffsetDateTime occurredAt;

    /** UUID của người tạo bản ghi (null nếu scheduler). */
    private UUID createdBy;

    /** Thời điểm bản ghi được tạo trong hệ thống. */
    private OffsetDateTime createdAt;
}
