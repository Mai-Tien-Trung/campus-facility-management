package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Projection row for resolving borrow context on SKU lifecycle logs.
 * Populated via JPQL constructor expression in {@code BorrowDetailSkuRepository}.
 */
@Getter
public class SkuBorrowContextRow {

    private final UUID skuId;
    private final UUID borrowRequestId;
    private final BorrowStatus borrowRequestStatus;
    private final String eventPurpose;
    private final OffsetDateTime borrowRequestCreatedAt;
    private final OffsetDateTime expectedBorrowDate;
    private final String borrowerName;
    private final String borrowerEmail;
    private final OffsetDateTime assignmentCreatedAt;
    private final OffsetDateTime assignmentUpdatedAt;
    private final boolean handoverConfirmedByAdmin;
    private final OffsetDateTime returnSubmittedAt;
    private final ItemCondition returnCondition;
    private final ItemCondition lecturerReturnCondition;
    private final boolean returnConfirmedByAdmin;

    public SkuBorrowContextRow(UUID skuId,
                               UUID borrowRequestId,
                               BorrowStatus borrowRequestStatus,
                               String eventPurpose,
                               OffsetDateTime borrowRequestCreatedAt,
                               OffsetDateTime expectedBorrowDate,
                               String borrowerName,
                               String borrowerEmail,
                               OffsetDateTime assignmentCreatedAt,
                               OffsetDateTime assignmentUpdatedAt,
                               boolean handoverConfirmedByAdmin,
                               OffsetDateTime returnSubmittedAt,
                               ItemCondition returnCondition,
                               ItemCondition lecturerReturnCondition,
                               boolean returnConfirmedByAdmin) {
        this.skuId = skuId;
        this.borrowRequestId = borrowRequestId;
        this.borrowRequestStatus = borrowRequestStatus;
        this.eventPurpose = eventPurpose;
        this.borrowRequestCreatedAt = borrowRequestCreatedAt;
        this.expectedBorrowDate = expectedBorrowDate;
        this.borrowerName = borrowerName;
        this.borrowerEmail = borrowerEmail;
        this.assignmentCreatedAt = assignmentCreatedAt;
        this.assignmentUpdatedAt = assignmentUpdatedAt;
        this.handoverConfirmedByAdmin = handoverConfirmedByAdmin;
        this.returnSubmittedAt = returnSubmittedAt;
        this.returnCondition = returnCondition;
        this.lecturerReturnCondition = lecturerReturnCondition;
        this.returnConfirmedByAdmin = returnConfirmedByAdmin;
    }
}
