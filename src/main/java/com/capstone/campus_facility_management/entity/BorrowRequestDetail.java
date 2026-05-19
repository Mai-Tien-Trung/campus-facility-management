package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "borrow_request_lines")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowRequestDetail extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private BorrowRequest borrowRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Column(name = "quantity", nullable = false)
    private int requestedQuantity;

    @Builder.Default
    @Column(name = "confirmed_by_admin", nullable = false)
    private boolean confirmedByAdmin = false;

    @Builder.Default
    @Column(name = "disapproved_by_admin", nullable = false)
    private boolean disapprovedByAdmin = false;

    @Column(name = "disapprove_note", columnDefinition = "TEXT")
    private String disapproveNote;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @OneToMany(mappedBy = "borrowRequestDetail", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<BorrowDetailSku> assignedSkus = new ArrayList<>();
}
