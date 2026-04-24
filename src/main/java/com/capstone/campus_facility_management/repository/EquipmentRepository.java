package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.Equipment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface EquipmentRepository extends JpaRepository<Equipment, UUID> {

    /**
     * Tìm kiếm thiết bị với bộ lọc động.
     * Thêm điều kiện e.deletedAt IS NULL tường minh vì @SQLRestriction
     * đôi khi không được apply tự động với @Query JPQL tùy chỉnh.
     */
    @Query("""
            SELECT e FROM Equipment e
            LEFT JOIN FETCH e.category
            LEFT JOIN FETCH e.brand
            WHERE e.deletedAt IS NULL
              AND (:categoryId IS NULL OR e.category.id = :categoryId)
              AND (:brandId IS NULL OR e.brand.id = :brandId)
              AND (:keyword IS NULL OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:managementType IS NULL OR e.managementType = :managementType)
            """)
    Page<Equipment> findWithFilters(
            @Param("categoryId") UUID categoryId,
            @Param("brandId") UUID brandId,
            @Param("keyword") String keyword,
            @Param("managementType") ManagementType managementType,
            Pageable pageable
    );

    /**
     * Pessimistic Write Lock — dùng khi cần thay đổi available_quantity.
     * Tránh race condition khi 2 request đồng thời thao tác cùng 1 thiết bị.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Equipment e WHERE e.id = :id AND e.deletedAt IS NULL")
    Optional<Equipment> findByIdWithLock(@Param("id") UUID id);

    /**
     * Guard khi xóa Category: từ chối nếu còn equipment đang dùng category này.
     * Delegate sang EquipmentCategoryRepository.existsActiveEquipmentByCategoryId()
     * — method này chỉ để phòng trường hợp cần dùng trực tiếp.
     */
    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    /**
     * Guard khi xóa Brand: từ chối nếu còn equipment đang dùng brand này.
     */
    boolean existsByBrandIdAndDeletedAtIsNull(UUID brandId);
}
