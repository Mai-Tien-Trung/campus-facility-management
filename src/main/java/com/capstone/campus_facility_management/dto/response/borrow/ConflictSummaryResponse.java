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
public class ConflictSummaryResponse {

    /** Số nhóm xung đột đang mở (chưa được giải quyết đủ). */
    private int openConflictGroups;

    /** Tổng số dòng chưa có quyết định đang nằm trong một nhóm xung đột. */
    private int undecidedConflictLines;
}
