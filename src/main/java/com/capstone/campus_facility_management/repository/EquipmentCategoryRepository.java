package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.EquipmentCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;
import java.util.Optional;

@Repository
public interface EquipmentCategoryRepository extends JpaRepository<EquipmentCategory, UUID> {

    /** Kiểm tra tên danh mục đã tồn tại chưa (dùng khi tạo/sửa) */
    boolean existsByName(String name);

    /** Kiểm tra tên tồn tại nhưng thuộc ID khác (dùng khi sửa — tránh conflict với chính nó) */
    boolean existsByNameAndIdNot(String name, UUID id);

    Optional<EquipmentCategory> findByNameIgnoreCase(String name);

    /**
     * Guard delete: kiểm tra còn equipment đang dùng category này không.
     * Chỉ đếm equipment chưa bị soft delete (deleted_at IS NULL).
     */
    @Query(value = """
            SELECT COUNT(*) > 0
            FROM equipment
            WHERE category_id = :categoryId
              AND deleted_at IS NULL
            """, nativeQuery = true)
    boolean existsActiveEquipmentByCategoryId(@Param("categoryId") UUID categoryId);
}
