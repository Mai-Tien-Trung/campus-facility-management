package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowScheduleConflict;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflict.ConflictStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BorrowScheduleConflictRepository extends JpaRepository<BorrowScheduleConflict, UUID> {

    @Query("""
            SELECT c FROM BorrowScheduleConflict c
            WHERE c.status = :status
            ORDER BY c.overlapStart ASC
            """)
    List<BorrowScheduleConflict> findByStatusOrderByOverlapStart(@Param("status") ConflictStatus status);

    long countByStatus(ConflictStatus status);

    Optional<BorrowScheduleConflict> findByExtensionIdAndStatus(UUID extensionId, ConflictStatus status);
}
