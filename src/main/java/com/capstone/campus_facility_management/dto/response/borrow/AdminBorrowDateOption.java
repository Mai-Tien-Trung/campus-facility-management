package com.capstone.campus_facility_management.dto.response.borrow;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

/**
 * Một ngày mượn dự kiến (theo lịch VN) và số đơn đang xử lý trong ngày đó.
 */
@Data
@Builder
public class AdminBorrowDateOption {

    private LocalDate date;
    private long count;
}
