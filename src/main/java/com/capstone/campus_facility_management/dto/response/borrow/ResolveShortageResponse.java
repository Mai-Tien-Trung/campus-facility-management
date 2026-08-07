package com.capstone.campus_facility_management.dto.response.borrow;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResolveShortageResponse {

    private BorrowResponse borrow;
    private int reducedBy;
    private int held;
}
