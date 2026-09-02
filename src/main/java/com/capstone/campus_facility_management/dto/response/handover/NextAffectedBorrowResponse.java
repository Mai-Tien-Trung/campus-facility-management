package com.capstone.campus_facility_management.dto.response.handover;

import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Thông tin đơn mượn APPROVED tiếp theo bị ảnh hưởng bởi đơn OVERDUE.
 * Được trả về để admin/borrower A biết nên bàn giao cho ai.
 */
@Data
@Builder
public class NextAffectedBorrowResponse {

    private UUID borrowRequestId;
    private UUID detailId;
    private String eventPurpose;
    private String eventLocation;
    private OffsetDateTime expectedBorrowDate;
    private OffsetDateTime expectedReturnDate;
    private String borrowerName;
    private String borrowerEmail;
    private String borrowerPhoneNumber;

    /** Số lượng thiết bị B đang cần (BY_QUANTITY) */
    private Integer requiredQuantity;

    /** Số lượng thiết bị B đã được phân bổ (thường = 0 khi APPROVED và chưa nhận) */
    private Integer fulfilledQuantity;

    /** Số lượng còn thiếu = requiredQuantity - fulfilledQuantity (BY_QUANTITY) */
    private Integer unmetQuantity;
}
