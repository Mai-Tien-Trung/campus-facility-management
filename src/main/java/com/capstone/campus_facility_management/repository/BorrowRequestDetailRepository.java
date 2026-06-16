package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface BorrowRequestDetailRepository extends JpaRepository<BorrowRequestDetail, UUID>,
        JpaSpecificationExecutor<BorrowRequestDetail> {

    /**
     * Lấy tất cả dòng thiết bị PENDING chưa có quyết định, kèm fetch join request và equipment
     * để tránh N+1 khi xử lý logic conflict.
     */
    @Query("""
            SELECT d FROM BorrowRequestDetail d
            JOIN FETCH d.borrowRequest r
            JOIN FETCH d.equipment e
            WHERE r.status = :status
              AND d.confirmedByAdmin = false
              AND d.disapprovedByAdmin = false
            """)
    List<BorrowRequestDetail> findAllUndecidedByRequestStatus(@Param("status") BorrowStatus status);

    /**
     * Tổng quantity đã được cam kết (confirmed lines) trong khoảng thời gian overlap.
     * Dùng để tính effective supply cho một conflict cluster.
     * "Cam kết" = APPROVED hoặc BORROWED và dòng đã được confirmedByAdmin.
     */
    @Query("""
            SELECT COALESCE(SUM(d.requestedQuantity), 0)
            FROM BorrowRequestDetail d
            JOIN d.borrowRequest r
            WHERE d.equipment.id = :equipmentId
              AND r.status IN :statuses
              AND d.confirmedByAdmin = true
              AND r.expectedBorrowDate < :windowEnd
              AND r.expectedReturnDate > :windowStart
            """)
    int sumCommittedQuantityOverlapping(
            @Param("equipmentId") UUID equipmentId,
            @Param("windowStart") OffsetDateTime windowStart,
            @Param("windowEnd") OffsetDateTime windowEnd,
            @Param("statuses") List<BorrowStatus> statuses
    );

    /**
     * Trả về tập ID của các dòng PENDING đang xung đột (có ít nhất 1 dòng PENDING khác
     * cùng thiết bị với khung thời gian trùng lặp và chưa có quyết định).
     * Dùng để đánh dấu nhanh cờ {@code isConflict} trong response của admin.
     */
    @Query("""
            SELECT DISTINCT d1.id FROM BorrowRequestDetail d1
            JOIN d1.borrowRequest r1
            JOIN BorrowRequestDetail d2 ON d2.equipment = d1.equipment AND d2.id <> d1.id
            JOIN d2.borrowRequest r2
            WHERE r1.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.PENDING
              AND r2.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.PENDING
              AND d1.confirmedByAdmin = false
              AND d1.disapprovedByAdmin = false
              AND d2.confirmedByAdmin = false
              AND d2.disapprovedByAdmin = false
              AND r1.expectedBorrowDate < r2.expectedReturnDate
              AND r2.expectedBorrowDate < r1.expectedReturnDate
            """)
    List<UUID> findAllConflictingDetailIds();
}
