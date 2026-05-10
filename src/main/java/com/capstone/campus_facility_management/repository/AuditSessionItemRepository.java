package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.AuditSessionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditSessionItemRepository extends JpaRepository<AuditSessionItem, UUID> {

    /**
     * Toàn bộ items của 1 phiếu — dùng cho API A3 (chi tiết phiếu).
     */
    List<AuditSessionItem> findAllBySessionId(UUID sessionId);

    /**
     * Lookup nhanh khi Admin quét barcode — API A4.
     * Tìm item theo session + mã SKU barcode.
     */
    Optional<AuditSessionItem> findBySessionIdAndSkuCode(UUID sessionId, String skuCode);

    /**
     * Tất cả BY_SERIAL items của 1 thiết bị trong phiếu.
     * Dùng khi complete (A6) để tính lostSkuIds cho 1 equipment.
     */
    @Query("""
            SELECT i FROM AuditSessionItem i
            WHERE i.sessionId = :sessionId
              AND i.equipmentId = :equipmentId
              AND i.skuId IS NOT NULL
            """)
    List<AuditSessionItem> findBySerialItemsBySessionAndEquipment(
            @Param("sessionId") UUID sessionId,
            @Param("equipmentId") UUID equipmentId
    );

    /**
     * Tất cả BY_QUANTITY items của 1 phiếu có countedQuantity != NULL.
     * Dùng khi complete (A6) để xử lý các thiết bị BY_QUANTITY có thay đổi.
     */
    @Query("""
            SELECT i FROM AuditSessionItem i
            WHERE i.sessionId = :sessionId
              AND i.skuId IS NULL
              AND i.countedQuantity IS NOT NULL
            """)
    List<AuditSessionItem> findByQuantityItemsWithCount(@Param("sessionId") UUID sessionId);

    /**
     * Lấy distinct equipmentId của tất cả BY_SERIAL items trong phiếu.
     * Dùng để nhóm items theo thiết bị khi complete (A6).
     */
    @Query("""
            SELECT DISTINCT i.equipmentId FROM AuditSessionItem i
            WHERE i.sessionId = :sessionId
              AND i.skuId IS NOT NULL
            """)
    List<UUID> findDistinctEquipmentIdsBySerialInSession(@Param("sessionId") UUID sessionId);

    /**
     * Đếm số items theo trạng thái is_found và isAutoConfirmed — phục vụ progress counters.
     * totalItems     = COUNT(*) WHERE sessionId = ?
     * foundItems     = COUNT(*) WHERE is_found = true
     * pendingItems   = COUNT(*) WHERE (is_found IS NULL OR is_found = false) AND is_auto_confirmed = false
     * autoConfirmed  = COUNT(*) WHERE is_auto_confirmed = true
     */
    long countBySessionId(UUID sessionId);

    long countBySessionIdAndIsFoundTrue(UUID sessionId);

    @Query("""
            SELECT COUNT(i) FROM AuditSessionItem i
            WHERE i.sessionId = :sessionId
              AND (i.isFound IS NULL OR i.isFound = false)
              AND i.isAutoConfirmed = false
            """)
    long countPendingItems(@Param("sessionId") UUID sessionId);

    long countBySessionIdAndIsAutoConfirmedTrue(UUID sessionId);
}
