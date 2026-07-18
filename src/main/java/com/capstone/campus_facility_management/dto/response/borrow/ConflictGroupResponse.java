package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Một nhóm xung đột — gộp tất cả các dòng PENDING tranh nhau cùng thiết bị
 * trong một khung thời gian trùng lặp vượt quá tồn kho khả dụng.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConflictGroupResponse {

    /**
     * Key ổn định để FE nhận diện nhóm qua nhiều lần reload:
     * {@code equipmentId::windowStart::windowEnd}
     */
    private String conflictGroupKey;

    /** Loại xung đột: {@code BORROW_VS_BORROW} (tính động) hoặc {@code EXTENSION_VS_BORROW} (đã lưu). */
    @Builder.Default
    private String conflictType = "BORROW_VS_BORROW";

    /** ID xung đột đã lưu — chỉ có với {@code EXTENSION_VS_BORROW}; null với nhóm tính động. */
    private UUID conflictId;

    /** Thông tin yêu cầu gia hạn — chỉ có với {@code EXTENSION_VS_BORROW}. */
    private ExtensionInfo extensionRequest;

    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;

    /** Tổng cung có thể duyệt = min(slot trong khung giờ, tồn kho vật lý hiện tại). */
    private int effectiveSupply;

    private int totalQuantity;

    private int availableQuantity;

    /** Tổng cầu PENDING trong nhóm (= sum of requestedQuantity). */
    private int totalDemand;

    /** Số lượng thiếu hụt (= totalDemand - effectiveSupply). */
    private int shortage;

    private OverlapWindow overlapWindow;

    /** Các dòng đang tranh nhau (chỉ gồm undecided lines trong cluster). */
    private List<ConflictLineResponse> lines;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class OverlapWindow {
        private OffsetDateTime start;
        private OffsetDateTime end;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConflictLineResponse {
        private UUID requestId;
        private UUID detailId;
        private String requesterName;
        private String requesterEmail;
        private String eventPurpose;
        private String eventLocation;
        private OffsetDateTime expectedBorrowDate;
        private OffsetDateTime expectedReturnDate;
        private int requestedQuantity;
        private OffsetDateTime createdAt;
    }

    /** Thông tin bên gia hạn trong một xung đột {@code EXTENSION_VS_BORROW}. */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExtensionInfo {
        private UUID extensionId;
        private UUID borrowRequestId;
        private String requesterName;
        private String requesterEmail;
        private String eventPurpose;
        private OffsetDateTime originalReturnDate;
        private OffsetDateTime newReturnDate;
        private String reason;
        private int requestedQuantity;
    }
}
