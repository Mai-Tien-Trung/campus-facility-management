package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.UserBlacklist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserBlacklistRepository extends JpaRepository<UserBlacklist, UUID> {

    Optional<UserBlacklist> findByUserId(UUID userId);

    @Query("""
            SELECT b FROM UserBlacklist b
            WHERE b.user.id = :userId
              AND (
                b.isPermanent = true
                OR b.expiresAt > :now
                OR b.blacklistedBy IS NULL
              )
            """)
    Optional<UserBlacklist> findActiveBlacklistByUserId(@Param("userId") UUID userId, @Param("now") Instant now);

    @Query("""
            SELECT b FROM UserBlacklist b
            WHERE b.expiresAt IS NOT NULL
              AND b.expiresAt <= :now
              AND b.isPermanent = false
            """)
    List<UserBlacklist> findExpiredBlacklists(@Param("now") Instant now);

    boolean existsByUserId(UUID userId);
}
