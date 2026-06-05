package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowResponse {

    private UUID id;
    private UUID requesterId;
    private String requesterName;
    private String requesterEmail;
    private BorrowStatus status;
    private String eventPurpose;
    private String eventLocation;
    private OffsetDateTime expectedBorrowDate;
    private OffsetDateTime expectedReturnDate;
    private OffsetDateTime actualReturnDate;
    private String rejectReason;
    private String adminNote;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private List<BorrowDetailResponse> details;
}
