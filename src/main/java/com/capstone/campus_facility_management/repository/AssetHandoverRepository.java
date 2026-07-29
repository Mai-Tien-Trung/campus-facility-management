package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest.HandoverStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssetHandoverRepository extends JpaRepository<AssetHandoverRequest, UUID> {

    /**
     * Kiểm tra xem đã tồn tại yêu cầu bàn giao PENDING cho đơn + thiết bị chưa.
     * Đảm bảo không tạo 2 yêu cầu bàn giao cho cùng đơn + thiết bị.
     */
    boolean existsByFromBorrowIdAndEquipmentIdAndStatus(
            UUID fromBorrowId, UUID equipmentId, HandoverStatus status);

    /**
     * Tất cả yêu cầu bàn giao gửi tới toBorrowId (borrower B cần quyết định).
     */
    @Query("""
            SELECT h FROM AssetHandoverRequest h
            JOIN FETCH h.fromBorrow fb
            JOIN FETCH h.equipment eq
            WHERE h.toBorrow.id = :toBorrowId
              AND h.status = :status
            """)
    List<AssetHandoverRequest> findByToBorrowIdAndStatus(
            @Param("toBorrowId") UUID toBorrowId,
            @Param("status") HandoverStatus status);

    /**
     * Tất cả yêu cầu bàn giao của một đơn OVERDUE (fromBorrow).
     */
    @Query("""
            SELECT h FROM AssetHandoverRequest h
            JOIN FETCH h.toBorrow tb
            JOIN FETCH h.equipment eq
            LEFT JOIN FETCH h.skus sk
            WHERE h.fromBorrow.id = :fromBorrowId
            ORDER BY h.createdAt DESC
            """)
    List<AssetHandoverRequest> findByFromBorrowId(@Param("fromBorrowId") UUID fromBorrowId);

    /**
     * Lấy yêu cầu bàn giao PENDING của đơn OVERDUE cho thiết bị cụ thể.
     */
    @Query("""
            SELECT h FROM AssetHandoverRequest h
            JOIN FETCH h.toBorrow tb
            JOIN FETCH h.equipment eq
            LEFT JOIN FETCH h.skus sk
            WHERE h.fromBorrow.id = :fromBorrowId
              AND h.equipment.id = :equipmentId
              AND h.status = 'PENDING'
            """)
    Optional<AssetHandoverRequest> findPendingByFromBorrowAndEquipment(
            @Param("fromBorrowId") UUID fromBorrowId,
            @Param("equipmentId") UUID equipmentId);

    /**
     * Yêu cầu bàn giao PENDING gửi tới borrower B (userId) cần quyết định.
     */
    @Query("""
            SELECT h FROM AssetHandoverRequest h
            JOIN FETCH h.fromBorrow fb
            JOIN FETCH h.equipment eq
            LEFT JOIN FETCH h.skus sk
            WHERE h.toBorrow.requesterId = :userId
              AND h.status = 'PENDING'
            ORDER BY h.createdAt DESC
            """)
    List<AssetHandoverRequest> findPendingForBorrowerB(@Param("userId") UUID userId);
}
