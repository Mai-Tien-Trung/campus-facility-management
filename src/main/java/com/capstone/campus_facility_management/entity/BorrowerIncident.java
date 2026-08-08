package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.BorrowerIncidentType;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Ghi nhận lịch sử sự cố của người mượn thiết bị.
 * Đây là append-only audit log — không chỉnh sửa sau khi tạo.
 *
 * <p>Các loại sự cố: NOT_COLLECTED, OVERDUE, DAMAGED, LOST.</p>
 */
@Entity
@Table(name = "borrower_incidents", indexes = {
        @Index(name = "idx_borrower_incidents_user_id", columnList = "user_id"),
        @Index(name = "idx_borrower_incidents_borrow_request_id", columnList = "borrow_request_id"),
        @Index(name = "idx_borrower_incidents_type", columnList = "type")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowerIncident extends BaseEntity {

    /** ID người mượn (borrower). */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** ID đơn mượn liên quan. */
    @Column(name = "borrow_request_id", nullable = false)
    private UUID borrowRequestId;

    /**
     * ID dòng thiết bị trong đơn mượn.
     * Null khi sự cố áp dụng cho toàn bộ đơn (NOT_COLLECTED, OVERDUE).
     */
    @Column(name = "borrow_request_detail_id")
    private UUID borrowRequestDetailId;

    /**
     * ID thiết bị liên quan.
     * Null khi không xác định được thiết bị cụ thể.
     */
    @Column(name = "equipment_id")
    private UUID equipmentId;

    /**
     * ID SKU cụ thể (chỉ cho BY_SERIAL).
     * Null khi không áp dụng (BY_QUANTITY, NOT_COLLECTED, OVERDUE).
     */
    @Column(name = "sku_id")
    private UUID skuId;

    /** Loại sự cố. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BorrowerIncidentType type;

    /**
     * Số lượng thiết bị liên quan đến sự cố.
     * Mặc định 1 (phù hợp với BY_SERIAL); BY_QUANTITY ghi số lượng thực tế.
     * NOT_COLLECTED và OVERDUE ghi tổng số lượng đang mượn.
     */
    @Builder.Default
    @Column(name = "quantity", nullable = false)
    private int quantity = 1;

    /** Mô tả chi tiết sự cố (auto-generated hoặc ghi chú admin). */
    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /** Thời điểm sự cố xảy ra theo nghĩa nghiệp vụ (ví dụ: khi trả hoặc khi đánh dấu OVERDUE). */
    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    /**
     * UUID của user tạo bản ghi này (admin, borrower B trong A→B handover, hoặc null nếu scheduler).
     */
    @Column(name = "created_by")
    private UUID createdBy;
}
