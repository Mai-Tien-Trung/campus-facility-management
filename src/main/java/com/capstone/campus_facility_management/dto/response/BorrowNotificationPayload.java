package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Payload gửi qua SSE khi trạng thái đơn mượn thay đổi.
 * Cả user lẫn admin đều nhận cùng cấu trúc này.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowNotificationPayload {

    /** Loại sự kiện: BORROW_APPROVED, BORROW_REJECTED, BORROW_RETURNED, NEW_BORROW_REQUEST, BORROW_RETURNING */
    private String type;

    private UUID requestId;

    private String eventPurpose;

    private BorrowStatus status;

    /** Thông điệp hiển thị cho người nhận */
    private String message;

    private OffsetDateTime timestamp;
}
