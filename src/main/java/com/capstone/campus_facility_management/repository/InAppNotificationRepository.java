package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.InAppNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface InAppNotificationRepository extends JpaRepository<InAppNotification, UUID> {

    Page<InAppNotification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    long countByUserIdAndReadFalse(UUID userId);

    Optional<InAppNotification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query("""
            UPDATE InAppNotification n
            SET n.read = true
            WHERE n.userId = :userId AND n.read = false
            """)
    int markAllReadForUser(@Param("userId") UUID userId);
}
