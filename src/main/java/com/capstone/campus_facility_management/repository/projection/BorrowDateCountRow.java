package com.capstone.campus_facility_management.repository.projection;

import java.time.LocalDate;

/**
 * Kết quả gom theo ngày mượn dự kiến (native query).
 */
public interface BorrowDateCountRow {

    LocalDate getBorrowDay();

    Long getCnt();
}
