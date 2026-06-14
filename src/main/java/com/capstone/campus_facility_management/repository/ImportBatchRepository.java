package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.ImportBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface ImportBatchRepository extends JpaRepository<ImportBatch, UUID> {

    List<ImportBatch> findByEquipmentIdOrderByCreatedAtDesc(UUID equipmentId);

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
