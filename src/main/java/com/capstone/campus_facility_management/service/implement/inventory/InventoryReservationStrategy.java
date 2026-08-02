package com.capstone.campus_facility_management.service.implement.inventory;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;

import java.time.OffsetDateTime;

/**
 * Strategy for inventory reservation operations that differ between BY_SERIAL and BY_QUANTITY.
 *
 * <p>Each implementation encapsulates how SKUs are reserved, released, returned,
 * and marked as borrowed for a specific {@link ManagementType}.</p>
 */
public interface InventoryReservationStrategy {

    ManagementType supports();

    /**
     * Reserve inventory when admin confirms a borrow request detail line.
     *
     * @param detail     the detail line being confirmed
     * @param equipment  the locked equipment entity
     * @param borrowDate truncated borrow start
     * @param returnDate truncated expected return
     * @param qty        requested quantity
     */
    void reserveOnConfirm(BorrowRequestDetail detail, Equipment equipment,
                          OffsetDateTime borrowDate, OffsetDateTime returnDate, int qty);

    /**
     * Release reservation when a detail line is disapproved or cancelled.
     */
    void releaseDetail(BorrowRequestDetail detail, Equipment equipment);

    /**
     * Release inventory after admin confirms equipment return.
     */
    void releaseOnReturn(BorrowRequestDetail detail, Equipment equipment);

    /**
     * Mark SKUs as BORROWED when admin hands over equipment to user.
     */
    void markBorrowed(BorrowRequestDetail detail, Equipment equipment);
}
