package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một bên tham gia xung đột lịch: hoặc chính yêu cầu gia hạn ({@code EXTENSION}),
 * hoặc một dòng thiết bị của đơn mượn PENDING ({@code PENDING_DETAIL}).
 */
@Entity
@Table(name = "borrow_schedule_conflict_participants")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowScheduleConflictParticipant extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_id", nullable = false)
    private BorrowScheduleConflict conflict;

    @Enumerated(EnumType.STRING)
    @Column(name = "participant_type", nullable = false, length = 20)
    private ParticipantType participantType;

    @Column(name = "borrow_request_id")
    private UUID borrowRequestId;

    /** Dòng thiết bị PENDING tranh chấp — null với bên EXTENSION. */
    @Column(name = "detail_id")
    private UUID detailId;

    @Column(name = "requested_quantity", nullable = false)
    @Builder.Default
    private int requestedQuantity = 0;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    public enum ParticipantType {
        EXTENSION,
        PENDING_DETAIL
    }
}
