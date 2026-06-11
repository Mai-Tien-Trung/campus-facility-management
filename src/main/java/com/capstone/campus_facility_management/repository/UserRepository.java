package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);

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
     * Tìm kiếm giảng viên đang hoạt động theo tên hoặc email (case-insensitive).
     * :keyword = null hoặc blank → trả về tất cả, giới hạn 10 kết quả.
     */
    @Query("""
            SELECT u FROM User u
            WHERE LOWER(u.role) = 'user'
              AND u.isActive = true
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(u.email)    LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY u.fullName ASC
            LIMIT 10
            """)
    List<User> searchActiveUsers(@org.springframework.data.repository.query.Param("keyword") String keyword);
}
