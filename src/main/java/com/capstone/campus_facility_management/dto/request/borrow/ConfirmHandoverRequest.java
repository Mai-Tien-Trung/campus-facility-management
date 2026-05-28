package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ConfirmHandoverRequest {

    /**
     * {@code true} — lecturer received equipment → BORROWED.
     * {@code false} — lecturer did not collect → NOT_COLLECTED + release inventory.
     */
    @NotNull(message = "collected is required.")
    private Boolean collected;

    private String adminNote;
}
