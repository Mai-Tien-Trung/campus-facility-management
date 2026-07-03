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

    @Query("""
                select case when count(vb) > 0 then true else false end
                from VenueBooking vb
                where vb.venue.id = :venueId
                  and vb.status <> com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CANCELLED
                  and vb.startTime < :endTime
                  and vb.endTime > :startTime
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
     * - endTime đã qua (booking đã kết thúc)
     * - checkInStatus = NOT_CHECKED_IN
     */
    @Query("""
                select vb
                from VenueBooking vb
                where vb.status = com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CONFIRMED
                  and vb.endTime < :now
                  and vb.checkInStatus = com.capstone.campus_facility_management.common.enums.VenueCheckInStatus.NOT_CHECKED_IN
            """)
    List<VenueBooking> findPotentialNoShows(@Param("now") Instant now);



    @Query("""
                select vb
                from VenueBooking vb
                order by vb.createdAt desc
            """)
    List<VenueBooking> findAllBookings();

    @Query("""
            select vb
            from VenueBooking vb
            where vb.venue.id = :venueId
              and vb.status <> com.capstone.campus_facility_management.common.enums.VenueBookingStatus.CANCELLED
              and (vb.startTime < :endTime and vb.endTime > :startTime)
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

    Page<VenueBooking> findByStatus(
            VenueBookingStatus status,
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

