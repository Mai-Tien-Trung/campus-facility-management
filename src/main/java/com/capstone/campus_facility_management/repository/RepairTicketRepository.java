package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.RepairTicket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface RepairTicketRepository extends JpaRepository<RepairTicket, UUID> {

    boolean existsByTicketCode(String ticketCode);

    @Query("""
            SELECT t FROM RepairTicket t
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(t.ticketCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<RepairTicket> search(@Param("keyword") String keyword, Pageable pageable);
}
