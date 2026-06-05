package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BorrowDisapproveDetailRequest {

    @NotBlank(message = "Disapprove note is required.")
    private String note;
}
