package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.ImportBatch;
import com.capstone.campus_facility_management.repository.projection.WarrantySummaryProjection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ImportBatchRepository extends JpaRepository<ImportBatch, UUID>,
        JpaSpecificationExecutor<ImportBatch> {

    @Query(value = """
            SELECT
              COALESCE(SUM(CASE WHEN ib.warranty_expires_at > :warningThreshold THEN ib.quantity ELSE 0 END), 0)::bigint AS "active",
              COALESCE(SUM(CASE WHEN ib.warranty_expires_at >= :now
                                AND ib.warranty_expires_at <= :warningThreshold THEN ib.quantity ELSE 0 END), 0)::bigint AS "expiringSoon",
              COALESCE(SUM(CASE WHEN ib.warranty_expires_at < :now THEN ib.quantity ELSE 0 END), 0)::bigint AS "expired",
              COALESCE(SUM(CASE WHEN ib.warranty_expires_at IS NULL THEN ib.quantity ELSE 0 END), 0)::bigint AS "unconfigured"
            FROM import_batches ib
            JOIN equipment e ON e.id = ib.equipment_id
            WHERE e.deleted_at IS NULL
              AND e.management_type = 'BY_QUANTITY'
            """, nativeQuery = true)
    WarrantySummaryProjection summarizeWarrantyStatuses(
            @Param("now") OffsetDateTime now,
            @Param("warningThreshold") OffsetDateTime warningThreshold
    );

    List<ImportBatch> findByEquipmentIdOrderByCreatedAtDesc(UUID equipmentId);

    List<ImportBatch> findAllByBatchCode(String batchCode);

    @Query("""
            SELECT ib FROM ImportBatch ib
            JOIN FETCH ib.equipment e
            WHERE e.id IN :equipmentIds
            ORDER BY e.name ASC, ib.createdAt DESC
            """)
    List<ImportBatch> findByEquipmentIds(@Param("equipmentIds") List<UUID> equipmentIds);

    List<ImportBatch> findByEquipmentIdAndUsableQuantityGreaterThanOrderByCreatedAtDesc(
            UUID equipmentId,
            int usableQuantity
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ib FROM ImportBatch ib WHERE ib.id = :id")
    Optional<ImportBatch> findByIdWithLock(@Param("id") UUID id);

    @Query("""
            SELECT ib FROM ImportBatch ib
            WHERE ib.equipment.id = :equipmentId
              AND (:batchId IS NULL OR ib.id = :batchId)
              AND (CAST(:warrantyFrom AS timestamp) IS NULL OR ib.warrantyExpiresAt >= :warrantyFrom)
              AND (CAST(:warrantyTo AS timestamp) IS NULL OR ib.warrantyExpiresAt <= :warrantyTo)
            ORDER BY ib.createdAt DESC
            """)
    List<ImportBatch> findByEquipmentIdWithFilters(
            @Param("equipmentId") UUID equipmentId,
            @Param("batchId") UUID batchId,
            @Param("warrantyFrom") OffsetDateTime warrantyFrom,
            @Param("warrantyTo") OffsetDateTime warrantyTo
    );

    @Query(value = "SELECT COUNT(ib) FROM ImportBatch ib " +
            "WHERE ib.equipment.id = :equipmentId " +
            "AND CAST(ib.createdAt AS localdate) = :date")
    long countBatchesByEquipmentAndDate(@Param("equipmentId") UUID equipmentId, @Param("date") LocalDate date);
}
