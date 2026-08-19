package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface VenueRepository extends JpaRepository<Venue, Integer> {

    /**
     * Find venues by status in the given collection.
     * Used for user-side filtering (only ACTIVE + MAINTENANCE).
     */
    List<Venue> findByStatusIn(Collection<VenueStatus> statuses);

    /**
     * Đếm phòng/sảnh đang được tính là "có thật" trong trường.
     *
     * ARCHIVED = phòng đã gỡ khỏi hệ thống nên không đếm; status NULL vẫn đếm vì
     * dữ liệu cũ có bản ghi chưa gán trạng thái, bỏ qua sẽ làm con số hụt đi.
     */
    @Query("""
                select count(v)
                from Venue v
                where v.status is null
                   or v.status <> com.capstone.campus_facility_management.common.enums.VenueStatus.ARCHIVED
            """)
    long countNotArchived();
}
