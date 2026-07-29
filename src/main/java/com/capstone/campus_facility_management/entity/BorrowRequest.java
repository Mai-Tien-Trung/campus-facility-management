package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "borrow_requests")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowRequest extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID requesterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    @Builder.Default
    private BorrowStatus status = BorrowStatus.DRAFT;

    @Column(name = "event_name", nullable = false, length = 200)
    private String eventPurpose;

    @Column(name = "event_location", length = 300)
    private String eventLocation;

    @Column(name = "borrow_date", nullable = false)
    private OffsetDateTime expectedBorrowDate;

    @Column(name = "expected_return_date", nullable = false)
    private OffsetDateTime expectedReturnDate;

    @Column(name = "actual_return_date")
    private OffsetDateTime actualReturnDate;

    /** Thời điểm đơn bị đánh dấu OVERDUE (null nếu chưa quá hạn). */
    @Column(name = "overdue_at")
    private OffsetDateTime overdueAt;

    @Column(name = "reject_reason", columnDefinition = "TEXT")
    private String rejectReason;

    @Column(name = "admin_note", columnDefinition = "TEXT")
    private String adminNote;

    @Column(name = "is_urgent", nullable = false)
    @Builder.Default
    private boolean isUrgent = false;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @OneToMany(mappedBy = "borrowRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<BorrowRequestDetail> details = new ArrayList<>();
}
