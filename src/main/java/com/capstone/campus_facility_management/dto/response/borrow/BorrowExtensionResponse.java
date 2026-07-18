package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.entity.BorrowExtensionRequest.ExtensionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Kết quả / trạng thái của một yêu cầu gia hạn đơn mượn.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowExtensionResponse {

    private UUID id;
    private UUID borrowRequestId;
    private UUID userId;
    private String requesterName;
    private String requesterEmail;
    private String eventPurpose;

    private OffsetDateTime originalReturnDate;
    private OffsetDateTime newReturnDate;
    private String reason;

    private ExtensionStatus status;
    private String rejectReason;
    private OffsetDateTime decidedAt;
    private UUID decidedBy;
    private OffsetDateTime createdAt;

    /** Số đơn DRAFT đang chặn (chỉ có ý nghĩa khi status = PENDING). */
    private int blockingRequestCount;

    /** ID xung đột lịch nếu status = IN_CONFLICT (để admin điều hướng). */
    private UUID conflictId;

    /** Thông điệp thân thiện mô tả kết quả cho FE hiển thị. */
    private String message;
}
