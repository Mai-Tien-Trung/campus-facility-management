package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.entity.VenueBooking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface VenueBookingRepository extends JpaRepository<VenueBooking, Integer> {

    /**
     * Đếm đơn đặt sảnh tạo từ mốc thời gian truyền vào (mọi trạng thái).
     * Cặp với BorrowRequestRepository.countCreatedSince để ra tổng yêu cầu 30 ngày.
     */
    @Query("select count(vb) from VenueBooking vb where vb.createdAt >= :since")
    long countCreatedSince(@Param("since") Instant since);

    /**
     * Xung đột dùng mốc kết thúc hiệu lực: check-out thủ công
     * nhả phòng tại checkedOutAt; các trường hợp khác giữ endTime.
     */
    @Query("""
                select case when count(vb) > 0 then true else false end
                from VenueBooking vb
                where vb.venue.id = :venueId
                  and vb.status <> com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CANCELLED
                  and vb.startTime < :endTime
                  and case
                        when vb.checkoutType = com.capstone.campus_facility_management.common.enums.VenueCheckoutType.MANUAL
                             and vb.checkedOutAt is not null
                        then vb.checkedOutAt
                        else vb.endTime
                      end > :startTime
            """)
    boolean existsOverlappingBooking(
            @Param("venueId") Integer venueId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime
    );

    @Query("""
                select vb
                from VenueBooking vb
                where vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
                  and vb.endTime > :now
                order by vb.startTime asc
            """)
    List<VenueBooking> findActiveBookings(@Param("now") Instant now);

    /**
     * Tìm các booking có thể bị đánh dấu NO_SHOW.
     * Điều kiện:
     * - Status = CONFIRMED
     * - startTime đã quá ngưỡng check-in trễ
     * - checkInStatus chưa có hoặc bằng NOT_CHECKED_IN
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
                  and vb.startTime <= :noShowCutoff
                  and (vb.checkInStatus is null
                       or vb.checkInStatus = com.capstone.campus_facility_management.common.enums.VenueCheckInStatus.NOT_CHECKED_IN)
            """)
    List<VenueBooking> findPotentialNoShows(@Param("noShowCutoff") Instant noShowCutoff);

    /**
     * Booking đã check-in nhưng chưa được người dùng trả phòng khi hết endTime.
     * Scheduler dùng danh sách này để tự chuyển sang COMPLETED, không áp dụng phạt.
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
                  and vb.checkInStatus = com.capstone.campus_facility_management.common.enums.VenueCheckInStatus.CHECKED_IN
                  and vb.endTime is not null
                  and vb.endTime <= :now
                order by vb.endTime asc
            """)
    List<VenueBooking> findBookingsReadyForAutoCompletion(@Param("now") Instant now);



    @Query("""
                select vb
                from VenueBooking vb
                order by vb.createdAt desc
            """)
    List<VenueBooking> findAllBookings();

    /** Cùng quy tắc mốc kết thúc hiệu lực với truy vấn overlap phía trên. */
    @Query("""
            select vb
            from VenueBooking vb
            where vb.venue.id = :venueId
              and vb.status <> com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CANCELLED
              and vb.startTime < :endTime
              and case
                    when vb.checkoutType = com.capstone.campus_facility_management.common.enums.VenueCheckoutType.MANUAL
                         and vb.checkedOutAt is not null
                    then vb.checkedOutAt
                    else vb.endTime
                  end > :startTime
            order by vb.startTime asc
        """)
    List<VenueBooking> findBookingsNearTimeSlot(
            @Param("venueId") Integer venueId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime
    );

    // ─── Mới bổ sung (2026-06-08) ─────────────────────────────────────────────

    /**
     * Lấy danh sách booking của 1 user, phân trang, lọc theo status (optional).
     * Trả về {@link Page} để Spring Data tự serialize thành JSON paginated.
     *
     * <p>Sắp xếp mặc định theo {@code createdAt DESC} — booking mới nhất lên đầu.</p>
     */
    @Query(value = """
                select vb from VenueBooking vb
                where vb.user.email = :email
                  and (:status is null or vb.status = :status)
            """,
            countQuery = """
                select count(vb) from VenueBooking vb
                where vb.user.email = :email
                  and (:status is null or vb.status = :status)
            """)
    Page<VenueBooking> findMyBookings(
            @Param("email") String email,
            @Param("status") com.capstone.campus_facility_management.common.enums.VenueBookingStatus status,
            Pageable pageable
    );

    /**
     * Lấy lịch đặt phòng (schedule) của 1 venue trong khoảng thời gian [from, to].
     * Chỉ trả về các booking còn hiệu lực (status = CONFIRMED).
     *
     * <p>Dùng cho trang chi tiết phòng ({@code GET /api/v1/venues/{id}/schedule}) —
     * hiển thị các khung giờ đã được book để user không pick trùng.</p>
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.venue.id = :venueId
                  and vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
                  and vb.startTime < :to
                  and vb.endTime > :from
                order by vb.startTime asc
            """)
    List<VenueBooking> findVenueSchedule(
            @Param("venueId") Integer venueId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * Per-venue schedule, status-agnostic (all statuses returned).
     * Used by the calendar view in FE (see ticket 2026-07-24) when the FE
     * does not pass a status filter. Equivalent to
     * {@link #findVenueScheduleByStatuses} with {@code statuses=[]} but avoids
     * the Hibernate 7 parameter-renaming bug that affects two-clause
     * predicates over a {@code Collection} parameter.
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.venue.id = :venueId
                  and vb.startTime < :to
                  and vb.endTime > :from
                order by vb.startTime asc
            """)
    List<VenueBooking> findVenueScheduleAllStatuses(
            @Param("venueId") Integer venueId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * Per-venue schedule with a non-empty status filter.
     * Service callers must guarantee {@code statuses} is non-empty; the
     * service dispatches to {@link #findVenueScheduleAllStatuses} when empty.
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.venue.id = :venueId
                  and vb.status in :statuses
                  and vb.startTime < :to
                  and vb.endTime > :from
                order by vb.startTime asc
            """)
    List<VenueBooking> findVenueScheduleByStatuses(
            @Param("venueId") Integer venueId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("statuses") java.util.Collection<VenueBookingStatus> statuses
    );

    /**
     * Global calendar (all venues), status-agnostic.
     * See {@link #findVenueScheduleAllStatuses} for rationale.
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.startTime < :to
                  and vb.endTime > :from
                order by vb.startTime asc
            """)
    List<VenueBooking> findSessionsAllStatuses(
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * Global calendar (all venues) with a non-empty status filter.
     * See {@link #findVenueScheduleByStatuses} for rationale.
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.status in :statuses
                  and vb.startTime < :to
                  and vb.endTime > :from
                order by vb.startTime asc
            """)
    List<VenueBooking> findSessionsByStatuses(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("statuses") java.util.Collection<VenueBookingStatus> statuses
    );

    Page<VenueBooking> findByStatus(
            VenueBookingStatus status,
            Pageable pageable
    );

    /**
     * Danh sách phiên booking cho admin — sắp theo thời gian đặt, mới nhất trước.
     *
     * <p>Không gom theo nhóm trạng thái: admin lọc CONFIRMED / NO_SHOW / COMPLETED
     * bằng query {@code status}. Trong mỗi trang, {@code startTime DESC, id DESC}
     * giữ thứ tự ổn định khi phân trang.</p>
     */
    @Query(value = """
            select vb
            from VenueBooking vb
            where (:status is null or vb.status = :status)
            order by vb.startTime desc, vb.id desc
            """,
            countQuery = """
            select count(vb)
            from VenueBooking vb
            where (:status is null or vb.status = :status)
            """)
    Page<VenueBooking> findAdminSessionsByStartTime(
            @Param("status") VenueBookingStatus status,
            Pageable pageable
    );

    /**
     * Lấy lịch đặt phòng đang diễn ra (active) của 1 venue tại thời điểm hiện tại.
     */
    @Query("""
        select vb
        from VenueBooking vb
        where vb.venue.id = :venueId
          and vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
          and vb.startTime <= :now
          and vb.endTime > :now
       """)
    Optional<VenueBooking> findActiveBookingByVenueId(
            @Param("venueId") Integer venueId,
            @Param("now") Instant now
    );
}

