package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import com.capstone.campus_facility_management.entity.SaleTicket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface SaleTicketRepository extends JpaRepository<SaleTicket, UUID> {

    boolean existsByTicketCode(String ticketCode);

    @Query("""
            SELECT t FROM SaleTicket t
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(t.ticketCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(t.buyer, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:status IS NULL OR t.status = :status)
            """)
    Page<SaleTicket> search(
            @Param("keyword") String keyword,
            @Param("status") SaleTicketStatus status,
            Pageable pageable);

    long countByStatus(SaleTicketStatus status);
}
