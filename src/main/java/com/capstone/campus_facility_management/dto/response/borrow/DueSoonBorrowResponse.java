package com.capstone.campus_facility_management.dto.response.borrow;

import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Đơn BORROWED sắp đến hạn trả — dùng cho tab Admin "Sắp đến hạn".
 */
@Data
@Builder
public class DueSoonBorrowResponse {

    private UUID borrowRequestId;
    private String eventPurpose;
    private String eventLocation;
    private OffsetDateTime expectedBorrowDate;
    private OffsetDateTime expectedReturnDate;

    /** Số phút còn lại đến expectedReturnDate (luôn &gt; 0). */
    private long minutesUntilReturn;

    private String borrowerName;
    private String borrowerEmail;
    private String borrowerPhoneNumber;
    private UUID borrowerUserId;

    /** Số dòng thiết bị đã duyệt (không bị từ chối). */
    private int confirmedLineCount;

    /** Ví dụ: "3 thiết bị". */
    private String equipmentSummary;
}
