package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.RepairTicketItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RepairTicketItemRepository extends JpaRepository<RepairTicketItem, UUID> {

    List<RepairTicketItem> findByTicketIdOrderByCreatedAtAsc(UUID ticketId);

    long countByTicketId(UUID ticketId);

    Optional<RepairTicketItem> findByIdAndTicketId(UUID id, UUID ticketId);

    @Query("""
            SELECT i.skuId FROM RepairTicketItem i
            JOIN RepairTicket t ON t.id = i.ticketId
            WHERE i.skuId IN :skuIds
              AND t.status = com.capstone.campus_facility_management.common.enums.RepairTicketStatus.OPEN
            """)
    List<UUID> findSkuIdsOnOpenTickets(@Param("skuIds") Collection<UUID> skuIds);

    @Query("""
            SELECT i.equipmentId FROM RepairTicketItem i
            JOIN RepairTicket t ON t.id = i.ticketId
            WHERE i.equipmentId IN :equipmentIds
              AND i.managementType = com.capstone.campus_facility_management.common.enums.ManagementType.BY_QUANTITY
              AND t.status IN (
                  com.capstone.campus_facility_management.common.enums.RepairTicketStatus.OPEN,
                  com.capstone.campus_facility_management.common.enums.RepairTicketStatus.IN_REPAIR
              )
            """)
    List<UUID> findQuantityEquipmentIdsOnActiveTickets(
            @Param("equipmentIds") Collection<UUID> equipmentIds);
}
