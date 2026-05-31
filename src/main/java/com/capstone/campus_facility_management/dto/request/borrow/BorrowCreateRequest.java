package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * Payload to create a new borrow request.
 * Inherits event purpose, date range, and equipment lines from {@link BorrowRequestPayload}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class BorrowCreateRequest extends BorrowRequestPayload {

    @NotNull(message = "Requester ID is required.")
    private UUID requesterId;
}
