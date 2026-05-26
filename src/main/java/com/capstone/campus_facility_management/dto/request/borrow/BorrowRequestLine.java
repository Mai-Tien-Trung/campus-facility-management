package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * A single equipment line inside a borrow request payload.
 * Extracted from the former {@code BorrowCreateRequest.BorrowCreateRequestLine} inner class
 * so that both create and update flows share the same type.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowRequestLine {

    @NotNull(message = "Equipment ID is required.")
    private UUID equipmentId;

    @NotNull(message = "Quantity is required.")
    @Min(value = 1, message = "Quantity must be at least 1.")
    private Integer quantity;

    private List<UUID> selectedSkuIds;
}
