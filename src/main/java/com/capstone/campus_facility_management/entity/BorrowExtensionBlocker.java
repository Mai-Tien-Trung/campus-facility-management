package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một đơn mượn DRAFT đang chặn một yêu cầu gia hạn.
 *
 * <p>Khi extension chỉ trùng với các đơn DRAFT, extension chuyển sang {@code PENDING}
 * và chờ đúng các đơn DRAFT này được finalize (CANCELLED hoặc chuyển PENDING).</p>
 */
@Entity
@Table(name = "borrow_extension_blockers")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowExtensionBlocker extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "extension_id", nullable = false)
    private BorrowExtensionRequest extension;

    @Column(name = "blocking_borrow_request_id", nullable = false)
    private UUID blockingBorrowRequestId;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
}
