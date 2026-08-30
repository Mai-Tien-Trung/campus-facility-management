package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);

    long countByRoleIgnoreCaseAndIsSuperAdminTrueAndIsActiveTrue(String role);

    /**
     * Active admin recipients for broadcast emails (case-insensitive role match).
     */
    @Query("""
            SELECT u FROM User u
            WHERE u.isActive = true
              AND LOWER(u.role) = 'admin'
            """)
    List<User> findActiveAdmins();

    /**
     * Đếm giảng viên đang hoạt động.
     *
     * Hệ thống chỉ có 2 role: 'admin' và 'user'; 'user' chính là giảng viên nên
     * điều kiện role viết lowercase giống các query khác trong repo này.
     */
    @Query("""
            SELECT COUNT(u) FROM User u
            WHERE u.isActive = true
              AND LOWER(u.role) = 'user'
            """)
    long countActiveLecturers();

    /**
     * Tìm kiếm giảng viên đang hoạt động theo tên, email hoặc số điện thoại (case-insensitive).
     * :keyword = null hoặc blank → trả về tất cả, giới hạn 10 kết quả.
     */
    @Query("""
            SELECT u FROM User u
            WHERE LOWER(u.role) = 'user'
              AND u.isActive = true
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(COALESCE(u.fullName, ''))    LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(u.email, ''))       LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(u.phoneNumber, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY u.fullName ASC
            LIMIT 10
            """)
    List<User> searchActiveUsers(@Param("keyword") String keyword);

    @Query("""
            SELECT u FROM User u
            WHERE (:active IS NULL OR u.isActive = :active)
              AND (:mustChangePassword IS NULL OR u.mustChangePassword = :mustChangePassword)
              AND (:role IS NULL OR LOWER(u.role) = :role)
              AND (
                    :keyword IS NULL OR :keyword = ''
                    OR (:field = 'all' AND (
                        LOWER(COALESCE(u.fullName, ''))    LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(COALESCE(u.email, ''))       LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(COALESCE(u.phoneNumber, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    ))
                    OR (:field = 'fullName'
                        AND LOWER(COALESCE(u.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
                    OR (:field = 'email'
                        AND LOWER(COALESCE(u.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
                    OR (:field = 'phoneNumber'
                        AND LOWER(COALESCE(u.phoneNumber, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
              )
            """)
    Page<User> searchUsersPage(
            @Param("keyword") String keyword,
            @Param("field") String field,
            @Param("active") Boolean active,
            @Param("mustChangePassword") Boolean mustChangePassword,
            @Param("role") String role,
            Pageable pageable);
}
