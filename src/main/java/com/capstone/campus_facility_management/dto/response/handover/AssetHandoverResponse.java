package com.capstone.campus_facility_management.dto.response.handover;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest.HandoverStatus;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class AssetHandoverResponse {

    private UUID id;

    private UUID fromBorrowId;
    private String fromBorrowerName;
    private String fromBorrowerEmail;

    private UUID toBorrowId;
    private String toBorrowerName;
    private String toBorrowerEmail;
    private String toEventPurpose;
    private OffsetDateTime toExpectedBorrowDate;

    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;

    private Integer transferQuantity;
    private List<HandoverSkuResponse> skus;

    /** BY_QUANTITY: số thiết bị tốt khai báo bởi A. */
    private Integer goodQuantity;
    /** BY_QUANTITY: số thiết bị hỏng khai báo bởi A. */
    private Integer damagedQuantity;
    /** BY_QUANTITY: số thiết bị mất khai báo bởi A. */
    private Integer lostQuantity;

    /** BY_QUANTITY: số thiết bị tốt xác nhận bởi B (final). */
    private Integer acceptedGoodQuantity;
    /** BY_QUANTITY: số thiết bị hỏng xác nhận bởi B (final). */
    private Integer acceptedDamagedQuantity;
    /** BY_QUANTITY: số thiết bị mất xác nhận bởi B (final). */
    private Integer acceptedLostQuantity;

    private HandoverStatus status;
    private String rejectReason;
    private String borrowerNote;
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    /**
     * True when B reported DAMAGED and admin has not yet finalized inventory.
     */
    private Boolean damagedAwaitingAdminConfirm;
}
