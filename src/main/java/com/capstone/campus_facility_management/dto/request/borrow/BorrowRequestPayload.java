package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Abstract base payload shared by create and update borrow request flows.
 * Holds the common contract: event purpose, date range, and equipment line items.
 */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public abstract class BorrowRequestPayload {

    @NotBlank(message = "Event purpose is required.")
    private String eventPurpose;

    @NotBlank(message = "Event location is required.")
    private String eventLocation;

    @NotNull(message = "Expected borrow date is required.")
    private OffsetDateTime expectedBorrowDate;

    @NotNull(message = "Expected return date is required.")
    private OffsetDateTime expectedReturnDate;

    @NotEmpty(message = "At least one equipment line is required.")
    @Valid
    private List<BorrowRequestLine> items;
}
