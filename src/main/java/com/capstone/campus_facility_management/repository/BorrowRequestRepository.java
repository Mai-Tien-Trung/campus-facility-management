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

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface BorrowRequestRepository extends JpaRepository<BorrowRequest, UUID>,
        JpaSpecificationExecutor<BorrowRequest> {

    /**
     * Lấy danh sách đơn mượn của một user, hỗ trợ filter theo status.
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

    /**
     * Lấy lịch sử mượn của user theo danh sách trạng thái cho trước.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.requesterId = :requesterId
              AND r.status IN :statuses
            ORDER BY r.createdAt DESC
            """)
    Page<BorrowRequest> findHistoryByRequesterId(
            @Param("requesterId") UUID requesterId,
            @Param("statuses") List<BorrowStatus> statuses,
            Pageable pageable
    );

    /**
     * Admin — lấy tất cả đơn mượn, hỗ trợ filter theo status và danh sách requester.
     * :status = null → tất cả status; :requesterIds = null → tất cả user.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE (:status IS NULL OR r.status = :status)
              AND (:requesterIds IS NULL OR r.requesterId IN :requesterIds)
            ORDER BY r.createdAt DESC
            """)
    Page<BorrowRequest> findAllForAdmin(
            @Param("status") BorrowStatus status,
            @Param("requesterIds") List<UUID> requesterIds,
            Pageable pageable
    );

    /**
     * APPROVED requests past pickup deadline: expectedBorrowDate + 24h &lt; now.
     * Equivalent to {@code expectedBorrowDate <= cutoff} where cutoff = now - 24 hours.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.APPROVED
              AND r.expectedBorrowDate <= :cutoff
            """)
    List<BorrowRequest> findApprovedPastPickupDeadline(@Param("cutoff") OffsetDateTime cutoff);

    /**
     * Admin — lịch sử đơn mượn theo danh sách trạng thái (NOT_COLLECTED, BORROWED, RETURNED).
     * :requesterIds = null → tất cả user.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status IN :statuses
              AND (:requesterIds IS NULL OR r.requesterId IN :requesterIds)
            ORDER BY r.createdAt DESC
            """)
    Page<BorrowRequest> findAdminHistory(
            @Param("statuses") List<BorrowStatus> statuses,
            @Param("requesterIds") List<UUID> requesterIds,
            Pageable pageable
    );
}
