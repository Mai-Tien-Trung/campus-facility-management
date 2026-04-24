package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EquipmentSkuRepository extends JpaRepository<EquipmentSku, UUID> {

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
     * Guard cho PUT equipment (managementType guard):
     * Kiểm tra thiết bị đã có SKU nào chưa.
     */
    boolean existsByEquipmentId(UUID equipmentId);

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
     * Tìm SKU theo mã SKU code — dùng khi in nhãn hoặc tra cứu.
     */
    Optional<EquipmentSku> findBySkuCode(String skuCode);
}
