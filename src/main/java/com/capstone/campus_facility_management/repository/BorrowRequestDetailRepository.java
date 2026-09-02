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
     * Tổng quantity đã cam kết (confirmed) overlap theo <strong>phút</strong>.
     * Occupancy: {@code [borrow, expected_return + buffer)}.
     */
    @Query(value = """
            SELECT COALESCE(SUM(d.outstanding_quantity), 0)
            FROM borrow_request_lines d
            JOIN borrow_requests r ON r.id = d.request_id
            WHERE d.equipment_id = :equipmentId
              AND r.status IN ('APPROVED', 'BORROWED', 'OVERDUE', 'RETURNING')
              AND d.confirmed_by_admin = true
              AND d.deleted_at IS NULL
              AND r.deleted_at IS NULL
              AND d.outstanding_quantity > 0
              AND date_trunc('minute', r.borrow_date) < date_trunc('minute', CAST(:windowEnd AS timestamptz))
              AND date_trunc('minute',
                    r.expected_return_date + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute')
                  ) > date_trunc('minute', CAST(:windowStart AS timestamptz))
            """, nativeQuery = true)
    int sumCommittedQuantityOverlapping(
            @Param("equipmentId") UUID equipmentId,
            @Param("windowStart") OffsetDateTime windowStart,
            @Param("windowEnd") OffsetDateTime windowEnd,
            @Param("bufferMinutes") int bufferMinutes
    );

    /**
     * Tổng SUM(quantity) chiếm slot overlap theo <strong>phút</strong>.
     * Occupancy gồm DRAFT|PENDING|APPROVED|BORROWED|OVERDUE|RETURNING đến
     * {@code expected_return + buffer}. Nửa khoảng: start &lt; otherEnd AND effectiveEnd &gt; otherStart.
     */
    @Query(value = """
            SELECT COALESCE(SUM(d.outstanding_quantity), 0)
            FROM borrow_request_lines d
            JOIN borrow_requests r ON r.id = d.request_id
            WHERE d.equipment_id = :equipmentId
              AND r.status IN ('DRAFT', 'PENDING', 'APPROVED', 'BORROWED', 'OVERDUE', 'RETURNING')
              AND d.disapproved_by_admin = false
              AND d.deleted_at IS NULL
              AND r.deleted_at IS NULL
              AND d.outstanding_quantity > 0
              AND date_trunc('minute', r.borrow_date) < date_trunc('minute', CAST(:returnDate AS timestamptz))
              AND date_trunc('minute',
                    r.expected_return_date + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute')
                  ) > date_trunc('minute', CAST(:borrowDate AS timestamptz))
              AND (CAST(:excludeRequestId AS uuid) IS NULL OR r.id <> CAST(:excludeRequestId AS uuid))
            """, nativeQuery = true)
    int sumOverlappingDemand(
            @Param("equipmentId") UUID equipmentId,
            @Param("borrowDate") OffsetDateTime borrowDate,
            @Param("returnDate") OffsetDateTime returnDate,
            @Param("excludeRequestId") UUID excludeRequestId,
            @Param("bufferMinutes") int bufferMinutes
    );

    /**
     * Có đơn overlap khung mượn VÀ được tạo ({@code created_at}) trong cùng phút với {@code creationMinute}.
     * Dùng để cho phép race: nhiều user bấm tạo trong cùng phút → bypass hard-block slot.
     */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM borrow_request_lines d
                JOIN borrow_requests r ON r.id = d.request_id
                WHERE d.equipment_id = :equipmentId
                  AND r.status IN ('DRAFT', 'PENDING', 'APPROVED', 'BORROWED', 'OVERDUE', 'RETURNING')
                  AND d.deleted_at IS NULL
                  AND r.deleted_at IS NULL
                  AND date_trunc('minute', r.borrow_date) < date_trunc('minute', CAST(:returnDate AS timestamptz))
                  AND date_trunc('minute',
                        r.expected_return_date + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute')
                      ) > date_trunc('minute', CAST(:borrowDate AS timestamptz))
                  AND date_trunc('minute', r.created_at) = date_trunc('minute', CAST(:creationMinute AS timestamptz))
                  AND (CAST(:excludeRequestId AS uuid) IS NULL OR r.id <> CAST(:excludeRequestId AS uuid))
            )
            """, nativeQuery = true)
    boolean existsOverlappingInSameCreationMinute(
            @Param("equipmentId") UUID equipmentId,
            @Param("borrowDate") OffsetDateTime borrowDate,
            @Param("returnDate") OffsetDateTime returnDate,
            @Param("creationMinute") OffsetDateTime creationMinute,
            @Param("excludeRequestId") UUID excludeRequestId,
            @Param("bufferMinutes") int bufferMinutes
    );

    /**
     * Dòng PENDING xung đột thật (SUM demand > effective supply), overlap theo phút.
     */
    @Query(value = """
            SELECT DISTINCT CAST(d1.id AS VARCHAR)
            FROM borrow_request_lines d1
            JOIN borrow_requests r1 ON r1.id = d1.request_id
            JOIN equipment e ON e.id = d1.equipment_id
            WHERE r1.status = 'PENDING'
              AND d1.confirmed_by_admin = false
              AND d1.disapproved_by_admin = false
              AND d1.deleted_at IS NULL
              AND r1.deleted_at IS NULL
              AND (
                SELECT COALESCE(SUM(d2.quantity), 0)
                FROM borrow_request_lines d2
                JOIN borrow_requests r2 ON r2.id = d2.request_id
                WHERE d2.equipment_id = d1.equipment_id
                  AND r2.status = 'PENDING'
                  AND d2.confirmed_by_admin = false
                  AND d2.disapproved_by_admin = false
                  AND d2.deleted_at IS NULL
                  AND r2.deleted_at IS NULL
                  AND date_trunc('minute', r2.borrow_date)
                      < date_trunc('minute', r1.expected_return_date
                          + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute'))
                  AND date_trunc('minute', r2.expected_return_date
                          + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute'))
                      > date_trunc('minute', r1.borrow_date)
              ) > (
                e.total_quantity - COALESCE((
                  SELECT SUM(d3.outstanding_quantity)
                  FROM borrow_request_lines d3
                  JOIN borrow_requests r3 ON r3.id = d3.request_id
                  WHERE d3.equipment_id = d1.equipment_id
                    AND r3.status IN ('APPROVED', 'BORROWED', 'OVERDUE', 'RETURNING')
                    AND d3.confirmed_by_admin = true
                    AND d3.deleted_at IS NULL
                    AND r3.deleted_at IS NULL
                    AND d3.outstanding_quantity > 0
                    AND date_trunc('minute', r3.borrow_date)
                        < date_trunc('minute', r1.expected_return_date
                            + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute'))
                    AND date_trunc('minute', r3.expected_return_date
                            + (CAST(:bufferMinutes AS integer) * INTERVAL '1 minute'))
                        > date_trunc('minute', r1.borrow_date)
                ), 0)
              )
            """, nativeQuery = true)
    List<String> findAllConflictingDetailIds(@Param("bufferMinutes") int bufferMinutes);

    /**
     * Các dòng thiết bị của đơn khác trùng khung gia hạn [windowStart, windowEnd)
     * cho một thiết bị, lọc theo danh sách trạng thái, loại trừ đơn hiện tại.
     *
     * <p>Chỉ lấy dòng chưa bị từ chối. Service tự phân loại hard/soft dựa trên
     * {@code request.status} và cờ {@code confirmedByAdmin}. Dùng cho luồng gia hạn.</p>
     */
    /**
     * Quy tắc biên (boundary rule): dùng <= cho cận windowEnd.
     *
     * <p>Nếu một đơn PENDING/DRAFT bắt đầu <em>đúng</em> phút extension kết thúc
     * (VD: extension đến 8:00, PENDING bắt đầu 8:00) thì thiết bị không thể được
     * trả và nhận trong cùng một phút → cần admin phối hợp, không tự duyệt.
     * Vì vậy dùng {@code r.expectedBorrowDate <= :windowEnd} thay vì {@code <}.</p>
     *
     * <p>Cận windowStart vẫn giữ {@code >} (strict) vì nếu đơn khác kết thúc
     * đúng lúc extension bắt đầu thì không có xung đột thực sự.</p>
     */
    @Query("""
            SELECT d FROM BorrowRequestDetail d
            JOIN FETCH d.borrowRequest r
            JOIN FETCH d.equipment e
            WHERE e.id = :equipmentId
              AND r.id <> :excludeRequestId
              AND r.status IN :statuses
              AND d.disapprovedByAdmin = false
              AND r.expectedBorrowDate <= :windowEnd
              AND r.expectedReturnDate > :windowStart
            """)
    List<BorrowRequestDetail> findOverlappingLinesForExtension(
            @Param("equipmentId") UUID equipmentId,
            @Param("windowStart") OffsetDateTime windowStart,
            @Param("windowEnd") OffsetDateTime windowEnd,
            @Param("statuses") List<BorrowStatus> statuses,
            @Param("excludeRequestId") UUID excludeRequestId
    );

    // ─────────────────────────────────────────────────────────────────────────
    // OVERDUE handover queries
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Tìm dòng APPROVED tiếp theo bị ảnh hưởng sau hết buffer.
     * Khác overlap lịch: {@code expectedBorrowDate >= bufferEnd} (đúng bufferEnd vẫn là next-affected).
     */
    @Query("""
            SELECT d FROM BorrowRequestDetail d
            JOIN FETCH d.borrowRequest r
            JOIN FETCH d.equipment e
            WHERE e.id = :equipmentId
              AND r.id <> :overdueRequestId
              AND r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.APPROVED
              AND d.disapprovedByAdmin = false
              AND r.expectedBorrowDate >= :bufferEnd
            ORDER BY r.expectedBorrowDate ASC
            """)
    List<BorrowRequestDetail> findNextAffectedApprovedLines(
            @Param("equipmentId") UUID equipmentId,
            @Param("overdueRequestId") UUID overdueRequestId,
            @Param("bufferEnd") OffsetDateTime bufferEnd
    );

    /**
     * Dòng đã duyệt trên đơn OVERDUE hoặc RETURNING, chưa confirm trả — đang giữ thiết bị ngoài kho.
     */
    @Query("""
            SELECT d FROM BorrowRequestDetail d
            JOIN FETCH d.borrowRequest r
            JOIN FETCH d.equipment e
            WHERE e.id = :equipmentId
              AND r.status IN (
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.OVERDUE,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.RETURNING
              )
              AND d.confirmedByAdmin = true
              AND d.disapprovedByAdmin = false
              AND d.returnConfirmedByAdmin = false
            """)
    List<BorrowRequestDetail> findHeldOutstandingDetailsByEquipment(@Param("equipmentId") UUID equipmentId);

    /**
     * Các dòng đã bàn giao thực tế, người mượn vẫn còn giữ thiết bị.
     * Dùng để giải thích số lượng ngoài kho trong báo cáo kiểm kê.
     */
    @Query("""
            SELECT d FROM BorrowRequestDetail d
            JOIN FETCH d.borrowRequest r
            JOIN FETCH d.equipment e
            WHERE e.id IN :equipmentIds
              AND r.status IN :statuses
              AND d.confirmedByAdmin = true
              AND d.disapprovedByAdmin = false
              AND d.handoverConfirmedByAdmin = true
              AND d.returnConfirmedByAdmin = false
              AND d.outstandingQuantity > 0
            ORDER BY e.name ASC, r.expectedBorrowDate ASC
            """)
    List<BorrowRequestDetail> findHandedOverOutstandingDetailsByEquipmentIds(
            @Param("equipmentIds") List<UUID> equipmentIds,
            @Param("statuses") List<BorrowStatus> statuses
    );

    /**
     * Tổng số lượng BY_QUANTITY đã bàn giao thực tế và chưa trả về kho.
     * Dùng để snapshot số lượng dự kiến còn trong kho khi tạo phiên kiểm kê.
     */
    @Query("""
            SELECT COALESCE(SUM(d.outstandingQuantity), 0)
            FROM BorrowRequestDetail d
            JOIN d.borrowRequest r
            WHERE d.equipment.id = :equipmentId
              AND r.status IN (
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.BORROWED,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.OVERDUE,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.RETURNING
              )
              AND d.confirmedByAdmin = true
              AND d.disapprovedByAdmin = false
              AND d.handoverConfirmedByAdmin = true
              AND d.returnConfirmedByAdmin = false
              AND d.outstandingQuantity > 0
            """)
    int sumHandedOverOutstandingQuantity(@Param("equipmentId") UUID equipmentId);

    /**
     * Tổng outstanding đang nằm ngoài kho (đã bàn giao / quá hạn / đang trả).
     * Dùng với {@code availableQuantity} để suy ra usable capacity cho BY_QUANTITY
     * (loại trừ đơn vị đã DAMAGED/LOST không còn quay lại kho).
     */
    @Query("""
            SELECT COALESCE(SUM(d.outstandingQuantity), 0)
            FROM BorrowRequestDetail d
            JOIN d.borrowRequest r
            WHERE d.equipment.id = :equipmentId
              AND r.status IN (
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.BORROWED,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.OVERDUE,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.RETURNING
              )
              AND d.outstandingQuantity > 0
            """)
    int sumPhysicallyOutstandingQuantity(@Param("equipmentId") UUID equipmentId);

    /**
     * Danh sách nơi lấy đã từng lưu trên dòng đơn (DISTINCT, không phân biệt hoa thường khi gom).
     * Chỉ dùng để gợi ý UI — không phải master inventory.
     */
    @Query(value = """
            SELECT DISTINCT ON (LOWER(TRIM(d.pickup_location))) TRIM(d.pickup_location)
            FROM borrow_request_lines d
            WHERE d.pickup_location IS NOT NULL
              AND TRIM(d.pickup_location) <> ''
              AND d.deleted_at IS NULL
            ORDER BY LOWER(TRIM(d.pickup_location)), TRIM(d.pickup_location)
            """, nativeQuery = true)
    List<String> findDistinctPickupLocations();
}
