package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest.ExtensionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface BorrowExtensionRepository extends JpaRepository<BorrowExtensionRequest, UUID> {

    /** Có yêu cầu gia hạn đang mở (PENDING/IN_CONFLICT) cho đơn mượn này không. */
    @Query("""
            SELECT COUNT(e) > 0 FROM BorrowExtensionRequest e
            WHERE e.borrowRequest.id = :borrowRequestId
              AND e.status IN (com.capstone.campus_facility_management.entity.BorrowExtensionRequest.ExtensionStatus.PENDING,
                               com.capstone.campus_facility_management.entity.BorrowExtensionRequest.ExtensionStatus.IN_CONFLICT)
            """)
    boolean existsOpenByBorrowRequestId(@Param("borrowRequestId") UUID borrowRequestId);

    /** Lịch sử gia hạn của một đơn mượn, mới nhất trước. */
    @Query("""
            SELECT e FROM BorrowExtensionRequest e
            WHERE e.borrowRequest.id = :borrowRequestId
            ORDER BY e.createdAt DESC
            """)
    List<BorrowExtensionRequest> findByBorrowRequestId(@Param("borrowRequestId") UUID borrowRequestId);

    /** Các yêu cầu gia hạn theo trạng thái — dùng cho scheduler revalidate. */
    List<BorrowExtensionRequest> findByStatus(ExtensionStatus status);
}
