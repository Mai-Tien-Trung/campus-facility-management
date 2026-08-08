package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một bản ghi lịch sử vòng đời đơn mượn — dùng cho timeline Admin.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowRequestHistoryResponse {

    private UUID id;
    private UUID borrowRequestId;
    private BorrowRequestHistoryAction action;
    private BorrowStatus fromStatus;
    private BorrowStatus toStatus;
    private UUID actorId;
    /** Email người thực hiện (null nếu hệ thống). */
    private String actorEmail;
    private String description;
    private OffsetDateTime createdAt;
}
