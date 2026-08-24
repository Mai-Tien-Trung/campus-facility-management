package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.Equipment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EquipmentRepository extends JpaRepository<Equipment, UUID>,
        JpaSpecificationExecutor<Equipment> {

    /**
     * Pessimistic Write Lock — dùng khi cần thay đổi available_quantity.
     * Tránh race condition khi 2 request đồng thời thao tác cùng 1 thiết bị.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Equipment e WHERE e.id = :id AND e.deletedAt IS NULL")
    Optional<Equipment> findByIdWithLock(@Param("id") UUID id);

    /**
     * Guard khi xóa Category: từ chối nếu còn equipment đang dùng category này.
     */
    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    /**
     * Guard khi xóa Brand: từ chối nếu còn equipment đang dùng brand này.
     */
    boolean existsByBrandIdAndDeletedAtIsNull(UUID brandId);

    Optional<Equipment> findFirstByNameIgnoreCaseAndCategoryIdAndBrandIdAndDeletedAtIsNull(
            String name, UUID categoryId, UUID brandId);

    Optional<Equipment> findFirstByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNull(
            String name, UUID categoryId);

    long countByDeletedAtIsNull();

    // ── Audit Session — scope queries ────────────────────────────────────────

    /** Toàn bộ equipment chưa soft-delete (scope = ALL) */
    List<Equipment> findByDeletedAtIsNull();

    /** Chỉ equipment theo ManagementType chưa soft-delete (scope = BY_SERIAL / BY_QUANTITY) */
    List<Equipment> findByDeletedAtIsNullAndManagementType(ManagementType managementType);

    @Query("""
            SELECT e FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND (:managementType IS NULL OR e.managementType = :managementType)
              AND (:categoryId IS NULL OR e.category.id = :categoryId)
              AND (:equipmentId IS NULL OR e.id = :equipmentId)
            """)
    List<Equipment> findAuditCandidates(
            @Param("managementType") ManagementType managementType,
            @Param("categoryId") UUID categoryId,
            @Param("equipmentId") UUID equipmentId
    );

    @Query("""
            SELECT e FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND (:managementType IS NULL OR e.managementType = :managementType)
              AND (:categoryId IS NULL OR e.category.id = :categoryId)
              AND e.id IN :equipmentIds
            """)
    List<Equipment> findAuditCandidatesByIds(
            @Param("managementType") ManagementType managementType,
            @Param("categoryId") UUID categoryId,
            @Param("equipmentIds") List<UUID> equipmentIds
    );

    /**
     * BY_QUANTITY đủ điều kiện gắn phiếu sửa:
     * có đơn vị trong pool sửa chữa (total - available - for_sale > 0),
     * chưa nằm trên phiếu OPEN/IN_REPAIR.
     */
    @Query(
            value = """
            SELECT e FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND e.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND (e.totalQuantity - e.availableQuantity - e.forSaleQuantity) > 0
              AND e.id NOT IN (
                  SELECT i.equipmentId FROM RepairTicketItem i
                  JOIN RepairTicket t ON t.id = i.ticketId
                  WHERE t.status IN (
                      com.capstone.campus_facility_management.common.enums.RepairTicketStatus.OPEN,
                      com.capstone.campus_facility_management.common.enums.RepairTicketStatus.IN_REPAIR
                  )
                    AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY e.name ASC
            """,
            countQuery = """
            SELECT COUNT(e) FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND e.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND (e.totalQuantity - e.availableQuantity - e.forSaleQuantity) > 0
              AND e.id NOT IN (
                  SELECT i.equipmentId FROM RepairTicketItem i
                  JOIN RepairTicket t ON t.id = i.ticketId
                  WHERE t.status IN (
                      com.capstone.campus_facility_management.common.enums.RepairTicketStatus.OPEN,
                      com.capstone.campus_facility_management.common.enums.RepairTicketStatus.IN_REPAIR
                  )
                    AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<Equipment> findEligibleQuantityForRepair(
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query(
            value = """
            SELECT e FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND e.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND e.forSaleQuantity > 0
              AND e.id NOT IN (
                  SELECT i.equipmentId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
                    AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY e.name ASC
            """,
            countQuery = """
            SELECT COUNT(e) FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND e.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND e.forSaleQuantity > 0
              AND e.id NOT IN (
                  SELECT i.equipmentId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
                    AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<Equipment> findEligibleQuantityForSale(
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query(
            value = """
            SELECT e FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND e.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND e.forSaleQuantity > 0
              AND e.id NOT IN (
                  SELECT i.equipmentId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
                    AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY e.name ASC
            """,
            countQuery = """
            SELECT COUNT(e) FROM Equipment e
            WHERE e.deletedAt IS NULL
              AND e.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND e.forSaleQuantity > 0
              AND e.id NOT IN (
                  SELECT i.equipmentId FROM SaleTicketItem i
                  JOIN SaleTicket t ON t.id = i.ticketId
                  WHERE t.status = com.capstone.campus_facility_management.common.enums.SaleTicketStatus.OPEN
                    AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              )
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<Equipment> findPendingQuantityForLiquidation(
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query("""
            SELECT COALESCE(SUM(e.forSaleQuantity), 0)
            FROM Equipment e
            WHERE e.deletedAt IS NULL
            """)
    long sumForSaleQuantity();
}
