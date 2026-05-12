package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.EquipmentAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EquipmentAuditRepository extends JpaRepository<EquipmentAudit, UUID> {

    /**
     * Toàn bộ phiếu kiểm kê, mới nhất lên trước.
     * Dùng @Query explicit thay vì method-name ordering để tránh conflict
     * khi Pageable từ client cũng mang sort parameter.
     */
    @Query("SELECT a FROM EquipmentAudit a ORDER BY a.createdAt DESC")
    Page<EquipmentAudit> findAllOrderByCreatedAtDesc(Pageable pageable);

    /**
     * Lịch sử kiểm kê của 1 thiết bị cụ thể, mới nhất lên trước.
     * Dùng cho API #23 GET /equipments/{id}/audits
     */
    @Query("SELECT a FROM EquipmentAudit a WHERE a.equipment.id = :equipmentId ORDER BY a.createdAt DESC")
    List<EquipmentAudit> findByEquipmentIdOrderByCreatedAtDesc(@Param("equipmentId") UUID equipmentId);

    /**
     * Thời điểm kiểm kê gần nhất của 1 thiết bị — dùng để populate {@code lastAuditedAt}
     * trong {@code EquipmentResponse}.
     * Trả {@code Optional.empty()} nếu thiết bị chưa từng kiểm kê.
     */
    @Query("SELECT MAX(a.createdAt) FROM EquipmentAudit a WHERE a.equipment.id = :equipmentId")
    Optional<OffsetDateTime> findLastAuditedAtByEquipmentId(@Param("equipmentId") UUID equipmentId);
}
