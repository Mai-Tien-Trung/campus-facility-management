package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.repository.projection.WarrantySummaryProjection;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EquipmentSkuRepository extends JpaRepository<EquipmentSku, UUID>,
        JpaSpecificationExecutor<EquipmentSku> {

    @Query(value = """
            SELECT
              COALESCE(SUM(CASE WHEN s.warranty_expires_at > :warningThreshold THEN 1 ELSE 0 END), 0)::bigint AS "active",
              COALESCE(SUM(CASE WHEN s.warranty_expires_at >= :now
                                AND s.warranty_expires_at <= :warningThreshold THEN 1 ELSE 0 END), 0)::bigint AS "expiringSoon",
              COALESCE(SUM(CASE WHEN s.warranty_expires_at < :now THEN 1 ELSE 0 END), 0)::bigint AS "expired",
              COALESCE(SUM(CASE WHEN s.warranty_expires_at IS NULL THEN 1 ELSE 0 END), 0)::bigint AS "unconfigured"
            FROM equipment_skus s
            JOIN equipment e ON e.id = s.equipment_id
            WHERE e.deleted_at IS NULL
              AND e.management_type = 'BY_SERIAL'
            """, nativeQuery = true)
    WarrantySummaryProjection summarizeWarrantyStatuses(
            @Param("now") java.time.OffsetDateTime now,
            @Param("warningThreshold") java.time.OffsetDateTime warningThreshold
    );

    /**
     * Lấy danh sách SKU của 1 thiết bị, có filter theo status.
     * Query phải join equipment và lọc deleted_at IS NULL để tránh trả về
     * SKU thuộc thiết bị đã bị soft delete.
     */
    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND (:status IS NULL OR s.status = :status)
              AND (:batchId IS NULL OR s.batch.id = :batchId)
              AND (CAST(:warrantyFrom AS timestamp) IS NULL OR s.warrantyExpiresAt >= :warrantyFrom)
              AND (CAST(:warrantyTo AS timestamp) IS NULL OR s.warrantyExpiresAt <= :warrantyTo)
            ORDER BY s.createdAt ASC
            """)
    List<EquipmentSku> findByEquipmentIdAndStatusAndFilters(
            @Param("equipmentId") UUID equipmentId,
            @Param("status") SkuStatus status,
            @Param("batchId") UUID batchId,
            @Param("warrantyFrom") java.time.OffsetDateTime warrantyFrom,
            @Param("warrantyTo") java.time.OffsetDateTime warrantyTo
    );

    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND (:status IS NULL OR s.status = :status)
            ORDER BY s.createdAt ASC
            """)
    List<EquipmentSku> findByEquipmentIdAndStatus(
            @Param("equipmentId") UUID equipmentId,
            @Param("status") SkuStatus status
    );

    /**
     * Lấy N SKU đầu tiên theo status — dùng trong lockEquipmentStock().
     * Lấy AVAILABLE SKU theo thứ tự tạo (FIFO).
     */
    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND s.status = :status
            ORDER BY s.createdAt ASC
            """)
    List<EquipmentSku> findTopNByEquipmentIdAndStatus(
            @Param("equipmentId") UUID equipmentId,
            @Param("status") SkuStatus status,
            Pageable pageable
    );

    /**
     * Đếm số SKU theo status của 1 thiết bị.
     */
    @Query("""
            SELECT COUNT(s) FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND s.status = :status
            """)
    long countByEquipmentIdAndStatus(
            @Param("equipmentId") UUID equipmentId,
            @Param("status") SkuStatus status
    );

    /**
     * Đếm số SKU "có thể sử dụng được" của một thiết bị BY_SERIAL.
     * Loại trừ DAMAGED, LOST, MAINTENANCE, FOR_SALE, DISPOSED — không thể bàn giao cho người mượn.
     * Dùng để tính {@code remainingInWindow} chính xác hơn {@code totalQuantity} (vốn có thể
     * chứa các SKU đã hỏng/mất từ trước khi có cơ chế trừ totalQuantity).
     */
    @Query("""
            SELECT COUNT(s) FROM EquipmentSku s
            WHERE s.equipment.id = :equipmentId
              AND s.equipment.deletedAt IS NULL
              AND s.status NOT IN (
                  com.capstone.campus_facility_management.common.enums.SkuStatus.DAMAGED,
                  com.capstone.campus_facility_management.common.enums.SkuStatus.LOST,
                  com.capstone.campus_facility_management.common.enums.SkuStatus.MAINTENANCE,
                  com.capstone.campus_facility_management.common.enums.SkuStatus.FOR_SALE,
                  com.capstone.campus_facility_management.common.enums.SkuStatus.DISPOSED
              )
            """)
    long countUsableSkusByEquipmentId(@Param("equipmentId") UUID equipmentId);

    /**
     * Guard cho PUT equipment (managementType guard):
     * Kiểm tra thiết bị đã có SKU nào chưa.
     */
    boolean existsByEquipmentId(UUID equipmentId);

    /**
     * Dùng trong AuditSession mới: chỉ đưa vào phiên các SKU thuộc phạm vi kiểm kê kho.
     * AVAILABLE cần scan; BORROWED/RESERVED được auto-confirm để giải thích vì sao không scan.
     */
    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND s.status IN :statuses
            ORDER BY s.createdAt ASC
            """)
    List<EquipmentSku> findByEquipmentIdAndStatusIn(
            @Param("equipmentId") UUID equipmentId,
            @Param("statuses") List<SkuStatus> statuses
    );

    /**
     * Auto-dispose DAMAGED SKU đã quá ngưỡng xử lý.
     * Chỉ áp dụng cho SKU thuộc equipment còn hoạt động và chưa được DISPOSED.
     */
    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN FETCH s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = :status
              AND s.damagedAt IS NOT NULL
              AND s.damagedAt <= :cutoff
              AND s.disposedAt IS NULL
            ORDER BY s.damagedAt ASC, s.createdAt ASC
            """)
    List<EquipmentSku> findDamagedSkusReadyForDisposal(
            @Param("status") SkuStatus status,
            @Param("cutoff") OffsetDateTime cutoff,
            Pageable pageable
    );

    /**
     * Guard cho DELETE equipment (soft delete):
     * Kiểm tra còn SKU đang borrowed hoặc reserved không.
     * Không cho xóa thiết bị đang có người mượn/đặt chỗ.
     */
    @Query("""
            SELECT COUNT(s) > 0 FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND s.status IN :statuses
            """)
    boolean existsByEquipmentIdAndStatusIn(
            @Param("equipmentId") UUID equipmentId,
            @Param("statuses") List<SkuStatus> statuses
    );

    /**
     * Tìm SKU theo ID, đảm bảo equipment cha chưa bị soft delete.
     */
    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE s.id = :skuId
              AND e.deletedAt IS NULL
            """)
    Optional<EquipmentSku> findByIdWithActiveEquipment(@Param("skuId") UUID skuId);

    /**
     * Borrow Flow — lấy nhiều SKU theo danh sách ID, dùng Pessimistic Write Lock
     * để ngăn race condition khi 2 request đồng thời chọn cùng một SKU.
     *
     * Timeout 3000 ms: nếu lock không acquire được trong 3 giây thì fail fast
     * thay vì chờ vô tận → tránh thread pile-up dưới tải cao.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000")})
    @Query("SELECT s FROM EquipmentSku s WHERE s.id IN :ids")
    List<EquipmentSku> findByIdIn(@Param("ids") List<UUID> ids);

    /**
     * Borrow Flow (auto-select) — chọn tự động N SKU AVAILABLE đầu tiên (FIFO) có Pessimistic Write Lock.
     * Dùng khi user không chỉ định SKU cụ thể; hệ thống tự phân bổ.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000")})
    @Query("""
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND s.status = :status
            ORDER BY s.createdAt ASC
            """)
    List<EquipmentSku> findTopNAvailableWithLock(
            @Param("equipmentId") UUID equipmentId,
            @Param("status") SkuStatus status,
            Pageable pageable
    );

    /**
     * Time-slot SKU assignment — chọn N SKU không có reservation chồng khung giờ yêu cầu.
     * Native query trả về ID only (Hibernate không cho @Lock trên native query).
     * Caller phải gọi {@link #findByIdIn(List)} để pessimistic lock các SKU đã chọn.
     */
    @Query(value = """
            SELECT s.id FROM equipment_skus s
            JOIN equipment e ON e.id = s.equipment_id
            WHERE s.equipment_id = :equipmentId
              AND e.deleted_at IS NULL
              AND s.status NOT IN ('DAMAGED', 'LOST', 'MAINTENANCE', 'FOR_SALE', 'DISPOSED')
              AND NOT EXISTS (
                SELECT 1 FROM borrow_items bi
                JOIN borrow_request_lines brl ON brl.id = bi.borrow_request_detail_id
                JOIN borrow_requests br ON br.id = brl.request_id
                WHERE bi.sku_id = s.id
                  AND bi.deleted_at IS NULL
                  AND brl.deleted_at IS NULL
                  AND br.deleted_at IS NULL
                  AND br.status IN ('PENDING', 'APPROVED', 'BORROWED', 'RETURNING')
                  AND brl.confirmed_by_admin = true
                  AND brl.disapproved_by_admin = false
                  AND bi.return_confirmed_by_admin = false
                  AND date_trunc('minute', br.borrow_date)
                      < date_trunc('minute', CAST(:returnDate AS timestamptz))
                  AND date_trunc('minute', br.expected_return_date)
                      > date_trunc('minute', CAST(:borrowDate AS timestamptz))
              )
            ORDER BY s.created_at ASC
            """, nativeQuery = true)
    List<UUID> findTopNSkuIdsWithNoOverlappingReservation(
            @Param("equipmentId") UUID equipmentId,
            @Param("borrowDate") java.time.OffsetDateTime borrowDate,
            @Param("returnDate") java.time.OffsetDateTime returnDate,
            Pageable pageable
    );

    /**
     * Same window filter as {@link #findTopNSkuIdsWithNoOverlappingReservation} but no pagination —
     * used to list serials for admin to pick before deduct/approve.
     */
    @Query(value = """
            SELECT s.id FROM equipment_skus s
            JOIN equipment e ON e.id = s.equipment_id
            WHERE s.equipment_id = :equipmentId
              AND e.deleted_at IS NULL
              AND s.status NOT IN ('DAMAGED', 'LOST', 'MAINTENANCE', 'FOR_SALE', 'DISPOSED')
              AND NOT EXISTS (
                SELECT 1 FROM borrow_items bi
                JOIN borrow_request_lines brl ON brl.id = bi.borrow_request_detail_id
                JOIN borrow_requests br ON br.id = brl.request_id
                WHERE bi.sku_id = s.id
                  AND bi.deleted_at IS NULL
                  AND brl.deleted_at IS NULL
                  AND br.deleted_at IS NULL
                  AND br.status IN ('PENDING', 'APPROVED', 'BORROWED', 'RETURNING')
                  AND brl.confirmed_by_admin = true
                  AND brl.disapproved_by_admin = false
                  AND bi.return_confirmed_by_admin = false
                  AND date_trunc('minute', br.borrow_date)
                      < date_trunc('minute', CAST(:returnDate AS timestamptz))
                  AND date_trunc('minute', br.expected_return_date)
                      > date_trunc('minute', CAST(:borrowDate AS timestamptz))
              )
            ORDER BY s.created_at ASC
            """, nativeQuery = true)
    List<UUID> findSkuIdsWithNoOverlappingReservation(
            @Param("equipmentId") UUID equipmentId,
            @Param("borrowDate") java.time.OffsetDateTime borrowDate,
            @Param("returnDate") java.time.OffsetDateTime returnDate
    );

    /**
     * Replacement-specific variant: only considers SKUs whose status is
     * {@code AVAILABLE} or {@code RESERVED} (never {@code BORROWED}).
     * Used exclusively for A→B handover shortage replacement so that
     * already-borrowed serials no longer waste the shortage quota.
     *
     * <p>{@code AVAILABLE} rows are sorted first so we exhaust free stock before
     * pulling from already-reserved (future-window) slots.
     */
    @Query(value = """
            SELECT s.id FROM equipment_skus s
            JOIN equipment e ON e.id = s.equipment_id
            WHERE s.equipment_id = :equipmentId
              AND e.deleted_at IS NULL
              AND s.status IN ('AVAILABLE', 'RESERVED')
              AND NOT EXISTS (
                SELECT 1 FROM borrow_items bi
                JOIN borrow_request_lines brl ON brl.id = bi.borrow_request_detail_id
                JOIN borrow_requests br ON br.id = brl.request_id
                WHERE bi.sku_id = s.id
                  AND bi.deleted_at IS NULL
                  AND brl.deleted_at IS NULL
                  AND br.deleted_at IS NULL
                  AND br.status IN ('PENDING', 'APPROVED', 'BORROWED', 'RETURNING')
                  AND brl.confirmed_by_admin = true
                  AND brl.disapproved_by_admin = false
                  AND bi.return_confirmed_by_admin = false
                  AND date_trunc('minute', br.borrow_date)
                        < date_trunc('minute', CAST(:returnDate AS timestamptz))
                  AND date_trunc('minute', br.expected_return_date)
                        > date_trunc('minute', CAST(:borrowDate AS timestamptz))
              )
            ORDER BY s.status ASC, s.created_at ASC
            """, nativeQuery = true)
    List<UUID> findTopNAvailableSkuIdsForReplacement(
            @Param("equipmentId") UUID equipmentId,
            @Param("borrowDate") java.time.OffsetDateTime borrowDate,
            @Param("returnDate") java.time.OffsetDateTime returnDate,
            Pageable pageable
    );

    /**
     * Kiểm tra SKU có reservation chồng khung giờ (đã confirm, còn hiệu lực) hay không.
     * Dùng khi admin chỉ định SKU cụ thể (urgent borrow).
     */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM borrow_items bi
                JOIN borrow_request_lines brl ON brl.id = bi.borrow_request_detail_id
                JOIN borrow_requests br ON br.id = brl.request_id
                WHERE bi.sku_id = :skuId
                  AND bi.deleted_at IS NULL
                  AND brl.deleted_at IS NULL
                  AND br.deleted_at IS NULL
                  AND br.status IN ('PENDING', 'APPROVED', 'BORROWED', 'RETURNING')
                  AND brl.confirmed_by_admin = true
                  AND brl.disapproved_by_admin = false
                  AND bi.return_confirmed_by_admin = false
                  AND date_trunc('minute', br.borrow_date)
                      < date_trunc('minute', CAST(:returnDate AS timestamptz))
                  AND date_trunc('minute', br.expected_return_date)
                      > date_trunc('minute', CAST(:borrowDate AS timestamptz))
            )
            """, nativeQuery = true)
    boolean existsOverlappingReservationForSku(
            @Param("skuId") UUID skuId,
            @Param("borrowDate") java.time.OffsetDateTime borrowDate,
            @Param("returnDate") java.time.OffsetDateTime returnDate
    );

    /**
     * Tìm SKU theo mã SKU code — dùng khi in nhãn hoặc tra cứu.
     */
    Optional<EquipmentSku> findBySkuCode(String skuCode);

    /**
     * Lấy sequence number lớn nhất hiện có của equipment này.
     * Parse từ phần cuối của sku_code (format: PREFIX-SUFFIX-SEQUENCE).
     *
     * AN TOÀN HƠN COUNT(*): nếu sau này có SKU bị hard delete,
     * COUNT sẽ trả số nhỏ hơn → sinh trùng mã.
     * MAX luôn trả đúng giá trị cao nhất đã từng dùng.
     *
     * Giả định: sku_code luôn có format X-Y-NNN (phần cuối là số nguyên 3 chữ số).
     * Assumption: project không bao giờ thay đổi format sku_code sau khi đã sinh.
     */
    @Query("""
            SELECT COALESCE(MAX(CAST(SUBSTRING(s.skuCode, LENGTH(s.skuCode) - 2) AS int)), 0)
            FROM EquipmentSku s
            WHERE s.equipment.id = :equipmentId
            """)
    int findMaxSequenceByEquipmentId(@Param("equipmentId") UUID equipmentId);

    /**
     * Đếm số SKU theo từng status — dùng cho Inventory Stats API (#17).
     * Join equipment để đảm bảo không đếm SKU thuộc equipment đã soft delete.
     */
    @Query("""
            SELECT COUNT(s) FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = :status
            """)
    long countByStatus(@Param("status") SkuStatus status);

    /**
     * Tổng SUM(available_quantity) tất cả equipment còn active — dùng cho Stats API.
     */
    @Query("""
            SELECT COALESCE(SUM(e.availableQuantity), 0)
            FROM Equipment e
            WHERE e.deletedAt IS NULL
            """)
    long sumAvailableQuantity();

    /**
     * Tổng SUM(total_quantity) tất cả equipment còn active — dùng cho Stats API.
     */
    @Query("""
            SELECT COALESCE(SUM(e.totalQuantity), 0)
            FROM Equipment e
            WHERE e.deletedAt IS NULL
            """)
    long sumTotalQuantity();

    /**
     * Export E1: đếm SKU theo status cho 1 equipment — dùng để build CSV columns
     * (borrowedQuantity, maintenanceQuantity, damagedQuantity, lostQuantity).
     */
    @Query("""
            SELECT COUNT(s) FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.id = :equipmentId
              AND e.deletedAt IS NULL
              AND s.status = :status
            """)
    long countSkuByEquipmentIdAndStatus(
            @Param("equipmentId") UUID equipmentId,
            @Param("status") SkuStatus status
    );

    /**
     * SKU DAMAGED đủ điều kiện gắn vào phiếu sửa chữa:
     * thiết bị chưa soft-delete, chưa nằm trên bất kỳ phiếu OPEN nào.
     */
    @Query(
            value = """
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = com.capstone.campus_facility_management.common.enums.SkuStatus.DAMAGED
              AND s.id NOT IN (
                  SELECT i.skuId FROM RepairTicketItem i
                  JOIN RepairTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.RepairTicketStatus.OPEN
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(s.skuCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY s.skuCode ASC
            """,
            countQuery = """
            SELECT COUNT(s) FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = com.capstone.campus_facility_management.common.enums.SkuStatus.DAMAGED
              AND s.id NOT IN (
                  SELECT i.skuId FROM RepairTicketItem i
                  JOIN RepairTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.RepairTicketStatus.OPEN
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(s.skuCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<EquipmentSku> findEligibleDamagedForRepair(
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query(
            value = """
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = com.capstone.campus_facility_management.common.enums.SkuStatus.FOR_SALE
              AND s.id NOT IN (
                  SELECT i.skuId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(s.skuCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY s.skuCode ASC
            """,
            countQuery = """
            SELECT COUNT(s) FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = com.capstone.campus_facility_management.common.enums.SkuStatus.FOR_SALE
              AND s.id NOT IN (
                  SELECT i.skuId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(s.skuCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<EquipmentSku> findEligibleForSaleSerial(
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query(
            value = """
            SELECT s FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = com.capstone.campus_facility_management.common.enums.SkuStatus.FOR_SALE
              AND s.id NOT IN (
                  SELECT i.skuId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(s.skuCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY s.skuCode ASC
            """,
            countQuery = """
            SELECT COUNT(s) FROM EquipmentSku s
            JOIN s.equipment e
            WHERE e.deletedAt IS NULL
              AND s.status = com.capstone.campus_facility_management.common.enums.SkuStatus.FOR_SALE
              AND s.id NOT IN (
                  SELECT i.skuId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(s.skuCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<EquipmentSku> findPendingSerialForLiquidation(
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
