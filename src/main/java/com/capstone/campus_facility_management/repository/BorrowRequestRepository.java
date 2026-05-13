package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BorrowRequestRepository extends JpaRepository<BorrowRequest, UUID>,
        JpaSpecificationExecutor<BorrowRequest> {

    /**
     * Lấy danh sách đơn mượn của một user, hỗ trợ filter theo status.
     * Sắp xếp mặc định theo createdAt DESC (mới nhất trước).
     * :status = null → trả tất cả status.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.requesterId = :requesterId
              AND (:status IS NULL OR r.status = :status)
            ORDER BY r.createdAt DESC
            """)
    Page<BorrowRequest> findByRequesterIdAndStatus(
            @Param("requesterId") UUID requesterId,
            @Param("status") BorrowStatus status,
            Pageable pageable
    );
}
