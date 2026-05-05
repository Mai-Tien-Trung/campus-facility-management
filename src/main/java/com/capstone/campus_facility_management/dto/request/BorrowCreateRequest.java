package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
public class BorrowCreateRequest {

    @NotNull(message = "Requester ID is required.")
    private UUID requesterId;

    @NotBlank(message = "Event purpose is required.")
    private String eventPurpose;

    @NotNull(message = "Expected borrow date is required.")
    private OffsetDateTime expectedBorrowDate;

    @NotNull(message = "Expected return date is required.")
    private OffsetDateTime expectedReturnDate;

    @NotEmpty(message = "At least one equipment line is required.")
    @Valid
    private List<BorrowCreateRequestLine> items;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BorrowCreateRequestLine {

        @NotNull(message = "Equipment ID is required.")
        private UUID equipmentId;

        @NotNull(message = "Quantity is required.")
        @Min(value = 1, message = "Quantity must be at least 1.")
        private Integer quantity;
        private List<UUID> selectedSkuIds;
    }
}
