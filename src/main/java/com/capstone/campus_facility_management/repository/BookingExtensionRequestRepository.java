package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface BookingExtensionRequestRepository extends JpaRepository<BookingExtensionRequest, UUID> {

    List<BookingExtensionRequest> findByBookingId(Integer bookingId);

    List<BookingExtensionRequest> findByUserId(UUID userId);

    /**
     * Get all extension requests with optional status filter, ordered by most recent first.
     */
    @Query("""
            SELECT e FROM BookingExtensionRequest e
            WHERE (:status IS NULL OR e.status = :status)
            ORDER BY e.createdAt DESC
            """)
    List<BookingExtensionRequest> findAllFiltered(
            @Param("status") BookingExtensionRequest.ExtensionStatus status
    );

    /**
     * Get extension requests decided by a specific admin, with optional status filter.
     * Ordered by decidedAt DESC so the most recent decisions show first.
     *
     * @param deciderId admin user id (null → all deciders)
     * @param status    status filter (null → any)
     */
    @Query("""
            SELECT e FROM BookingExtensionRequest e
            WHERE e.decidedBy IS NOT NULL
              AND (:deciderId IS NULL OR e.decidedBy = :deciderId)
              AND (:status IS NULL OR e.status = :status)
            ORDER BY e.decidedAt DESC
            """)
    List<BookingExtensionRequest> findDecisionsByAdmin(
            @Param("deciderId") UUID deciderId,
            @Param("status") BookingExtensionRequest.ExtensionStatus status
    );

    /**
     * S3 – true when the given booking already has an extension in the given status.
     * Used to enforce single in-flight extension (no two PENDING requests for the same booking).
     */
    boolean existsByBookingIdAndStatus(
            @Param("bookingId") Integer bookingId,
            @Param("status") BookingExtensionRequest.ExtensionStatus status
    );

    /**
     * C1 – fetch all extension requests for a booking that are in a specific status.
     * Used for cascade cleanup: when a booking is marked NO_SHOW / CANCELLED / COMPLETED,
     * any PENDING extensions are auto-rejected.
     */
    List<BookingExtensionRequest> findByBookingIdAndStatus(
            @Param("bookingId") Integer bookingId,
            @Param("status") BookingExtensionRequest.ExtensionStatus status
    );

    /**
     * Auto-approve scheduler: tìm các extension PENDING đã gửi đủ N phút mà chưa ai duyệt.
     * {@code cutoff} = now − autoApproveMinutes (OffsetDateTime — cùng kiểu {@code createdAt}).
     */
    @Query("""
            SELECT DISTINCT e FROM BookingExtensionRequest e
            JOIN FETCH e.booking b
            LEFT JOIN FETCH b.venue
            LEFT JOIN FETCH e.user
            WHERE e.status = :status
              AND e.createdAt <= :cutoff
            ORDER BY e.createdAt ASC
            """)
    List<BookingExtensionRequest> findPendingOlderThan(
            @Param("status") BookingExtensionRequest.ExtensionStatus status,
            @Param("cutoff") OffsetDateTime cutoff);

    /**
     * Map extension UUID → booking Integer, dùng enrich {@code NotificationResponse.bookingId}
     * khi đọc danh sách thông báo (refId là UUID gia hạn, không phải id đặt sảnh).
     */
    @Query("""
            SELECT e.id AS id, e.booking.id AS bookingId
            FROM BookingExtensionRequest e
            WHERE e.id IN :ids
            """)
    List<ExtensionBookingIdView> findBookingIdsByExtensionIds(@Param("ids") Collection<UUID> ids);

    interface ExtensionBookingIdView {
        UUID getId();
        Integer getBookingId();
    }
}
