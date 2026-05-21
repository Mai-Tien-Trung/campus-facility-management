package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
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
    private OffsetDateTime expectedBorrowDate;
    private OffsetDateTime expectedReturnDate;
    private OffsetDateTime actualReturnDate;
    private String rejectReason;
    private String adminNote;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private List<BorrowDetailResponse> details;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BorrowDetailResponse {

        private UUID id;
        private UUID equipmentId;
        private String equipmentName;
        private int requestedQuantity;
        private boolean confirmedByAdmin;
        private boolean disapprovedByAdmin;
        private String disapproveNote;
        private boolean returnConfirmedByAdmin;
        private String returnImageUrl;
        private String returnNote;
        private ItemCondition returnCondition;
        private List<BorrowAssignedSkuResponse> assignedSkus;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BorrowAssignedSkuResponse {

        private UUID id;
        private UUID equipmentSkuId;
        private String skuCode;
        private ItemCondition returnCondition;
    }
}
