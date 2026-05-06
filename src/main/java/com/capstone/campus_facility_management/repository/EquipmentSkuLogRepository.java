package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.EquipmentSkuLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface EquipmentSkuLogRepository extends JpaRepository<EquipmentSkuLog, UUID> {

    /**
     * API #25 — Lịch sử trạng thái của 1 SKU cụ thể.
     * Sắp xếp mới nhất lên trước.
     */
    @Query("SELECT l FROM EquipmentSkuLog l WHERE l.sku.id = :skuId ORDER BY l.createdAt DESC")
    List<EquipmentSkuLog> findBySkuId(@Param("skuId") UUID skuId);

    /**
     * API #26 — Toàn bộ lịch sử SKU của 1 thiết bị (tất cả mã serial).
     * Sắp xếp mới nhất lên trước.
     */
    @Query("SELECT l FROM EquipmentSkuLog l WHERE l.sku.equipment.id = :equipmentId ORDER BY l.createdAt DESC")
    List<EquipmentSkuLog> findByEquipmentId(@Param("equipmentId") UUID equipmentId);
}
