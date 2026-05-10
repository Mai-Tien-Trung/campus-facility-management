package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.AuditSessionStatus;
import com.capstone.campus_facility_management.entity.AuditSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface AuditSessionRepository extends JpaRepository<AuditSession, UUID> {

    /**
     * Toàn bộ phiếu kiểm kê, mới nhất lên trước — API A2.
     * Dùng @Query explicit để tránh conflict khi Pageable từ client mang sort param.
     */
    @Query("SELECT s FROM AuditSession s ORDER BY s.createdAt DESC")
    Page<AuditSession> findAllOrderByCreatedAtDesc(Pageable pageable);

    /**
     * Kiểm tra có phiếu IN_PROGRESS nào đang mở không.
     * Dùng để cảnh báo Admin khi tạo phiếu mới trong khi còn phiếu dở.
     */
    boolean existsByStatus(AuditSessionStatus status);

    /**
     * Resolve tên Admin tạo phiếu — JOIN với bảng users.
     * Dùng trong AuditSessionResponse.createdByName.
     */
    @Query("""
            SELECT s.createdBy FROM AuditSession s WHERE s.id = :id
            """)
    UUID findCreatedByById(@Param("id") UUID id);
}
