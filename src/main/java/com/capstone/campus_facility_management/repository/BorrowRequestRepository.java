package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.response.EquipmentFrequency;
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
     * Đếm đơn mượn được tạo từ mốc thời gian truyền vào.
     *
     * Dùng cho số liệu công khai ở trang landing nên đếm mọi trạng thái
     * (kể cả CANCELLED): con số muốn nói "hệ thống nhận bao nhiêu yêu cầu",
     * không phải "bao nhiêu đơn thành công".
     */
    @Query("""
            SELECT COUNT(r) FROM BorrowRequest r
            WHERE r.deletedAt IS NULL
              AND r.createdAt >= :since
            """)
    long countCreatedSince(@Param("since") OffsetDateTime since);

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
     * Admin — lấy tất cả đơn mượn, hỗ trợ filter theo status và keyword.
     * :status = null → tất cả status (luôn loại trừ DRAFT).
     * :keyword = null/blank → không lọc.
     * Keyword khớp mã đơn (UUID / 8 ký tự đầu), mục đích, hoặc email người mượn.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status != com.capstone.campus_facility_management.common.enums.BorrowStatus.DRAFT
              AND (:status IS NULL OR r.status = :status)
              AND (
                    :keyword IS NULL OR :keyword = ''
                    OR LOWER(r.eventPurpose) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(REPLACE(CAST(r.id AS string), '-', '')) LIKE LOWER(CONCAT('%', REPLACE(:keyword, '-', ''), '%'))
                    OR EXISTS (
                         SELECT 1 FROM User u
                         WHERE u.id = r.requesterId
                           AND LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    )
              )
            ORDER BY r.createdAt DESC
            """)
    Page<BorrowRequest> findAllForAdmin(
            @Param("status") BorrowStatus status,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    /**
     * Tìm các đơn DRAFT đã hết cửa sổ chỉnh sửa (createdAt <= cutoff).
     * Dùng cho scheduler tự động chuyển DRAFT → PENDING.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.DRAFT
              AND r.createdAt <= :cutoff
            """)
    List<BorrowRequest> findDraftRequestsPastWindow(@Param("cutoff") OffsetDateTime cutoff);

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
     * PENDING requests created before the given cutoff — dùng cho admin reminder.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.PENDING
              AND r.createdAt <= :cutoff
            ORDER BY r.createdAt ASC
            """)
    List<BorrowRequest> findStalePendingRequests(@Param("cutoff") OffsetDateTime cutoff);

    /**
     * APPROVED requests eligible for U7 pickup reminder:
     * {@code expectedBorrowDate <= now + pickupBefore} — sắp tới hoặc đã quá hạn nhưng chưa NOT_COLLECTED.
     * Trạng thái APPROVED đủ để biết chưa hết grace (expiry job chưa chạy).
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.APPROVED
              AND r.expectedBorrowDate <= :reminderUpper
            ORDER BY r.expectedBorrowDate ASC
            """)
    List<BorrowRequest> findApprovedNeedingPickupReminder(
            @Param("reminderUpper") OffsetDateTime reminderUpper);

    /**
     * Admin — lịch sử đơn mượn theo danh sách trạng thái (NOT_COLLECTED, RETURNED, REJECTED).
     * :keyword = null/blank → không lọc.
     * Keyword khớp mã đơn (UUID / 8 ký tự đầu), mục đích, hoặc email người mượn.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status IN :statuses
              AND (
                    :keyword IS NULL OR :keyword = ''
                    OR LOWER(r.eventPurpose) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(REPLACE(CAST(r.id AS string), '-', '')) LIKE LOWER(CONCAT('%', REPLACE(:keyword, '-', ''), '%'))
                    OR EXISTS (
                         SELECT 1 FROM User u
                         WHERE u.id = r.requesterId
                           AND LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    )
              )
            ORDER BY r.createdAt DESC
            """)
    Page<BorrowRequest> findAdminHistory(
            @Param("statuses") List<BorrowStatus> statuses,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    /**
     * Venue-global equipment frequency: count how many times each equipment was borrowed
     * when ANY user had an active venue booking at the specified venue.
     * Matches borrow requests where expectedBorrowDate overlaps with any venue booking.
     */
    @Query("""
            SELECT new com.capstone.campus_facility_management.dto.response.EquipmentFrequency(
                brd.equipment.id,
                COUNT(DISTINCT br.id),
                CAST(0 AS long),                                                                                                                                                                                                                                                                                            \s
                CAST(0.0 AS double)
            )
            FROM BorrowRequest br
            JOIN br.details brd
            JOIN VenueBooking vb ON vb.venue.id = :venueId
                AND br.expectedBorrowDate <= vb.endTime
                AND br.expectedReturnDate >= vb.startTime
            WHERE br.status IN :completedStatuses
              AND brd.equipment.availableQuantity > 0
            GROUP BY brd.equipment.id
            ORDER BY COUNT(DISTINCT br.id) DESC
            """)
    List<EquipmentFrequency> findVenueGlobalEquipmentFrequency(
            @Param("venueId") Integer venueId,
            @Param("completedStatuses") List<BorrowStatus> completedStatuses
    );

    /**
     * User-specific equipment frequency: count how many times a specific user borrowed each equipment.
     */
    @Query("""
            SELECT new com.capstone.campus_facility_management.dto.response.EquipmentFrequency(
                brd.equipment.id,
                CAST(0 AS long),
                COUNT(DISTINCT br.id),
                CAST(0.0 AS double)
            )
            FROM BorrowRequest br
            JOIN br.details brd
            WHERE br.requesterId = :userId
              AND br.status IN :completedStatuses
            GROUP BY brd.equipment.id
            """)
    List<EquipmentFrequency> findUserEquipmentFrequency(
            @Param("userId") UUID userId,
            @Param("completedStatuses") List<BorrowStatus> completedStatuses
    );

    // ─────────────────────────────────────────────────────────────────────────
    // OVERDUE workflow queries
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * BORROWED requests whose expectedReturnDate has passed (now >= expectedReturnDate).
     * Dùng cho scheduler chuyển BORROWED → OVERDUE.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.BORROWED
              AND r.expectedReturnDate <= :now
            """)
    List<BorrowRequest> findBorrowedPastReturnDeadline(@Param("now") OffsetDateTime now);

    /**
     * BORROWED requests approaching return deadline:
     * expectedReturnDate trong khoảng (now, now + reminderBefore].
     * Dùng để gửi reminder cho borrower.
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.BORROWED
              AND r.expectedReturnDate > :now
              AND r.expectedReturnDate <= :reminderUpper
            """)
    List<BorrowRequest> findBorrowedNeedingReturnReminder(
            @Param("now") OffsetDateTime now,
            @Param("reminderUpper") OffsetDateTime reminderUpper);

    /**
     * Tất cả đơn đang OVERDUE (cho admin UI).
     */
    @Query("""
            SELECT r FROM BorrowRequest r
            WHERE r.status = com.capstone.campus_facility_management.common.enums.BorrowStatus.OVERDUE
            ORDER BY r.overdueAt ASC
            """)
    List<BorrowRequest> findAllOverdue();

    long countByStatus(BorrowStatus status);
}
