package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.EquipmentBorrowPenalty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface EquipmentBorrowPenaltyRepository extends JpaRepository<EquipmentBorrowPenalty, UUID> {

    /**
     * Find all active (not yet restored) penalties for a user.
     */
    @Query("""
            SELECT p FROM EquipmentBorrowPenalty p
            WHERE p.user.id = :userId
              AND p.isRestored = false
            ORDER BY p.expiresAt ASC
            """)
    List<EquipmentBorrowPenalty> findActivePenaltiesByUserId(@Param("userId") UUID userId);

    /**
     * Find expired penalties that haven't been restored yet.
     */
    @Query("""
            SELECT p FROM EquipmentBorrowPenalty p
            WHERE p.expiresAt <= :now
              AND p.isRestored = false
            """)
    List<EquipmentBorrowPenalty> findExpiredUnrestoredPenalties(@Param("now") Instant now);

    /**
     * Find all penalties (active + restored) ordered by most recent first.
     * Used for the admin overview, which must show venue AND borrow penalties.
     */
    @Query("SELECT p FROM EquipmentBorrowPenalty p ORDER BY p.createdAt DESC")
    List<EquipmentBorrowPenalty> findAllOrderByCreatedAtDesc();

    /**
     * Calculate total active penalty tokens for a user.
     */
    @Query("""
            SELECT COALESCE(SUM(p.tokensDeducted), 0)
            FROM EquipmentBorrowPenalty p
            WHERE p.user.id = :userId
              AND p.isRestored = false
            """)
    Integer sumActivePenaltyTokens(@Param("userId") UUID userId);

    /**
     * True if this borrow request already has an unrestored penalty whose reason
     * starts with the given prefix (e.g. {@code NOT_COLLECTED:} or {@code OVERDUE:}).
     */
    @Query("""
            SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END
            FROM EquipmentBorrowPenalty p
            WHERE p.borrowRequest.id = :borrowRequestId
              AND p.isRestored = false
              AND p.reason LIKE CONCAT(:reasonPrefix, '%')
            """)
    boolean existsActiveByBorrowRequestIdAndReasonPrefix(
            @Param("borrowRequestId") UUID borrowRequestId,
            @Param("reasonPrefix") String reasonPrefix);
}
