package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.EquipmentBrand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;
import java.util.Optional;

@Repository
public interface EquipmentBrandRepository extends JpaRepository<EquipmentBrand, UUID> {

    /** Kiểm tra tên thương hiệu đã tồn tại chưa (dùng khi tạo/sửa) */
    boolean existsByNameIgnoreCase(String name);

    /** Kiểm tra tên tồn tại nhưng thuộc ID khác (dùng khi sửa — tránh conflict với chính nó) */
    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    Optional<EquipmentBrand> findByNameIgnoreCase(String name);

    /**
     * Guard delete: kiểm tra còn equipment đang dùng brand này không.
     * Chỉ đếm equipment chưa bị soft delete (deleted_at IS NULL).
     */
    @Query(value = """
            SELECT COUNT(*) > 0
            FROM equipment
            WHERE brand_id = :brandId
              AND deleted_at IS NULL
            """, nativeQuery = true)
    boolean existsActiveEquipmentByBrandId(@Param("brandId") UUID brandId);
}
