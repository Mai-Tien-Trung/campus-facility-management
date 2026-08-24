package com.capstone.campus_facility_management.mapper;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowAssignedSkuResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowDetailResponse;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.dto.response.borrow.QuantityBreakdownResponse;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowReturnQuantityBreakdown;
import com.capstone.campus_facility_management.entity.ConditionQuantitySnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class BorrowRequestMapper {

    private final BorrowTimingProperties borrowTiming;

    /** BorrowRequest entity → BorrowResponse DTO (nested details & SKUs). */
    public BorrowResponse toResponse(BorrowRequest entity) {
        if (entity == null) {
            return null;
        }
        List<BorrowDetailResponse> detailRows = entity.getDetails() == null
                ? List.of()
                : entity.getDetails().stream().map(this::toDetailResponse).toList();

        OffsetDateTime editDeadline = entity.getStatus() == BorrowStatus.DRAFT && entity.getCreatedAt() != null
                ? entity.getCreatedAt().plus(borrowTiming.getDraft().getWindowPeriod())
                : null;

        return BorrowResponse.builder()
                .id(entity.getId())
                .requesterId(entity.getRequesterId())
                .status(entity.getStatus())
                .isUrgent(entity.isUrgent())
                .eventPurpose(entity.getEventPurpose())
                .eventLocation(entity.getEventLocation())
                .expectedBorrowDate(entity.getExpectedBorrowDate())
                .expectedReturnDate(entity.getExpectedReturnDate())
                .actualReturnDate(entity.getActualReturnDate())
                .rejectReason(entity.getRejectReason())
                .adminNote(entity.getAdminNote())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .editDeadline(editDeadline)
                .details(detailRows)
                .build();
    }

    public BorrowDetailResponse toDetailResponse(BorrowRequestDetail detail) {
        if (detail == null) {
            return null;
        }
        List<BorrowAssignedSkuResponse> skuRows = detail.getAssignedSkus() == null
                ? List.of()
                : detail.getAssignedSkus().stream().map(this::toAssignedSkuResponse).toList();
        List<QuantityBreakdownResponse> breakdownRows = detail.getQuantityBreakdown() == null
                ? List.of()
                : detail.getQuantityBreakdown().stream().map(this::toBreakdownResponse).toList();
        List<QuantityBreakdownResponse> lecturerBreakdownRows = detail.getLecturerQuantityBreakdown() == null
                ? List.of()
                : detail.getLecturerQuantityBreakdown().stream().map(this::toLecturerBreakdownResponse).toList();
        return BorrowDetailResponse.builder()
                .id(detail.getId())
                .equipmentId(detail.getEquipment() != null ? detail.getEquipment().getId() : null)
                .equipmentName(detail.getEquipment() != null ? detail.getEquipment().getName() : null)
                .managementType(detail.getEquipment() != null ? detail.getEquipment().getManagementType() : null)
                .requestedQuantity(detail.getRequestedQuantity())
                .totalQuantity(detail.getEquipment() != null ? detail.getEquipment().getTotalQuantity() : 0)
                .availableQuantity(detail.getEquipment() != null ? detail.getEquipment().getAvailableQuantity() : 0)
                .inventoryDeducted(detail.isInventoryDeducted())
                .deductedQuantity(detail.getDeductedQuantity())
                .excludedSkuIds(detail.getExcludedSkuIds() != null ? detail.getExcludedSkuIds() : List.of())
                .outstandingQuantity(detail.effectiveOutstandingQuantity())
                .confirmedByAdmin(detail.isConfirmedByAdmin())
                .disapprovedByAdmin(detail.isDisapprovedByAdmin())
                .disapproveNote(detail.getDisapproveNote())
                .handoverConfirmedByAdmin(detail.isHandoverConfirmedByAdmin())
                .returnConfirmedByAdmin(detail.isReturnConfirmedByAdmin())
                .returnSubmitted(detail.getReturnSubmittedAt() != null
                        || (detail.getAssignedSkus() != null && detail.getAssignedSkus().stream()
                        .anyMatch(s -> s.getReturnSubmittedAt() != null && !s.isReturnConfirmedByAdmin()))
                        || (detail.getQuantityBreakdown() != null && detail.getQuantityBreakdown().stream()
                        .anyMatch(BorrowReturnQuantityBreakdown::isPending)))
                .returnImageUrl(detail.getReturnImageUrl())
                .returnNote(detail.getReturnNote())
                .returnCondition(detail.getReturnCondition())
                .assignedSkus(skuRows)
                .quantityBreakdown(breakdownRows)
                .lecturerQuantityBreakdown(lecturerBreakdownRows)
                .originalRequestedQuantity(detail.getOriginalRequestedQuantity())
                .quantityReductionNote(detail.getQuantityReductionNote())
                .pickupLocation(detail.getPickupLocation())
                .build();
    }

    public QuantityBreakdownResponse toBreakdownResponse(BorrowReturnQuantityBreakdown b) {
        if (b == null) return null;
        return QuantityBreakdownResponse.builder()
                .condition(b.getCondition())
                .quantity(b.getQuantity())
                .pending(b.isPending())
                .build();
    }

    public QuantityBreakdownResponse toLecturerBreakdownResponse(ConditionQuantitySnapshot b) {
        if (b == null) return null;
        return QuantityBreakdownResponse.builder()
                .condition(b.getCondition())
                .quantity(b.getQuantity())
                .pending(false)
                .build();
    }

    public BorrowAssignedSkuResponse toAssignedSkuResponse(BorrowDetailSku detailSku) {
        if (detailSku == null) {
            return null;
        }
        return BorrowAssignedSkuResponse.builder()
                .id(detailSku.getId())
                .equipmentSkuId(detailSku.getEquipmentSku() != null ? detailSku.getEquipmentSku().getId() : null)
                .skuCode(detailSku.getEquipmentSku() != null ? detailSku.getEquipmentSku().getSkuCode() : null)
                .returnCondition(detailSku.getReturnCondition())
                .lecturerReturnCondition(detailSku.getLecturerReturnCondition())
                .returnSubmitted(detailSku.getReturnSubmittedAt() != null && !detailSku.isReturnConfirmedByAdmin())
                .returnConfirmedByAdmin(detailSku.isReturnConfirmedByAdmin())
                .build();
    }
}
