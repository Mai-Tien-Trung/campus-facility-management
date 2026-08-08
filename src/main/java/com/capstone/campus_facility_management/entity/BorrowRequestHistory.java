package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lịch sử vòng đời của đơn mượn — append-only.
 * Không thay thế {@code borrower_incidents} (sự cố người mượn).
 *
 * <p>Không extend BaseEntity vì bảng không có {@code updated_at}.</p>
 */
@Entity
@Table(name = "borrow_request_histories", indexes = {
        @Index(name = "idx_borrow_request_histories_request_id", columnList = "borrow_request_id"),
        @Index(name = "idx_borrow_request_histories_created_at", columnList = "created_at")
})
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowRequestHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "borrow_request_id", nullable = false)
    private UUID borrowRequestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private BorrowRequestHistoryAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20)
    private BorrowStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 20)
    private BorrowStatus toStatus;

    /** UUID người thực hiện; null nếu scheduler/hệ thống. */
    @Column(name = "actor_id")
    private UUID actorId;

    @Column(columnDefinition = "TEXT")
    private String description;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
