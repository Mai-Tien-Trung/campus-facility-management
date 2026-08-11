package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionBorrowExplanationResponse {

    private UUID requestId;
    private String requestCode;
    private UUID requesterId;
    private String requesterName;
    private String requesterEmail;
    private Integer quantity;
    private BorrowStatus status;
    private OffsetDateTime expectedBorrowDate;
    private OffsetDateTime expectedReturnDate;
}
