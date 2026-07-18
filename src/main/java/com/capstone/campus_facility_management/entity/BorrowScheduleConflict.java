package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Xung đột lịch giữa một yêu cầu gia hạn và một hoặc nhiều đơn mượn PENDING
 * tranh nhau cùng thiết bị trong khoảng thời gian gia hạn.
 *
 * <p>Được hiển thị trong module Quản lý xung đột để admin quyết định.</p>
 */
@Entity
@Table(name = "borrow_schedule_conflicts")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowScheduleConflict extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "extension_id", nullable = false)
    private BorrowExtensionRequest extension;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private ConflictStatus status = ConflictStatus.OPEN;

    @Column(name = "overlap_start", nullable = false)
    private OffsetDateTime overlapStart;

    @Column(name = "overlap_end", nullable = false)
    private OffsetDateTime overlapEnd;

    @Column(name = "shortage", nullable = false)
    @Builder.Default
    private int shortage = 0;

    @Column(name = "total_demand", nullable = false)
    @Builder.Default
    private int totalDemand = 0;

    @Column(name = "effective_supply", nullable = false)
    @Builder.Default
    private int effectiveSupply = 0;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @OneToMany(mappedBy = "conflict", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<BorrowScheduleConflictParticipant> participants = new ArrayList<>();

    public enum ConflictStatus {
        OPEN,
        RESOLVED
    }
}
