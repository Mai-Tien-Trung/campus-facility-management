package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.ImportBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface ImportBatchRepository extends JpaRepository<ImportBatch, UUID> {

    List<ImportBatch> findByEquipmentIdOrderByCreatedAtDesc(UUID equipmentId);

    @Query(value = "SELECT COUNT(ib) FROM ImportBatch ib " +
            "WHERE ib.equipment.id = :equipmentId " +
            "AND CAST(ib.createdAt AS localdate) = :date")
    long countBatchesByEquipmentAndDate(@Param("equipmentId") UUID equipmentId, @Param("date") LocalDate date);
}
