package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Builder
public class AuditSessionBorrowExplanationResponse {

    /**
     * Có giá trị với thiết bị BY_SERIAL để chỉ rõ cá thể nào đang ở ngoài kho.
     * NULL với thiết bị BY_QUANTITY vì phần giải thích được gom theo số lượng.
     */
    private UUID skuId;
    private String skuCode;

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
