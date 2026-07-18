package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.entity.BorrowExtensionBlocker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface BorrowExtensionBlockerRepository extends JpaRepository<BorrowExtensionBlocker, UUID> {

    List<BorrowExtensionBlocker> findByExtensionId(UUID extensionId);

    /** Các extension đang chờ đúng đơn DRAFT vừa được finalize. */
    @Query("""
            SELECT b FROM BorrowExtensionBlocker b
            WHERE b.blockingBorrowRequestId = :blockingBorrowRequestId
            """)
    List<BorrowExtensionBlocker> findByBlockingBorrowRequestId(
            @Param("blockingBorrowRequestId") UUID blockingBorrowRequestId);
}
