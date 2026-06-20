package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import java.time.Instant;
import java.util.UUID;

/**
 * Mapping table between Venue and Equipment for smart suggestions.
 * Stores rules: which equipment should be suggested for which venue.
 *
 * Examples:
 * - Venue(id=1, "Hall A", capacity=200) → Equipment projector, mic, screen, etc.
 * - Venue(id=2, "Meeting Room B", capacity=20) → Equipment whiteboard, marker, etc.
 */
@Entity
@Table(name = "equipment_suggestions")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class EquipmentSuggestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    /**
     * Priority rank: higher = more likely to suggest first.
     * E.g., projector=1, screen=2, mic=3 for conference hall.
     */
    @Column(name = "priority", nullable = false)
    @Builder.Default
    private Integer priority = 0;

    /**
     * Min capacity threshold: suggest only if venue.capacity >= this value.
     * E.g., projector only for rooms >= 30 people.
     */
    @Column(name = "min_capacity")
    private Integer minCapacity;

    /**
     * Max capacity threshold: suggest only if venue.capacity <= this value.
     * E.g., whiteboard only for rooms <= 50 people.
     */
    @Column(name = "max_capacity")
    private Integer maxCapacity;

    /**
     * Suggested quantity for this equipment when suggesting.
     * E.g., for 100-person hall: suggest 2 projectors, 5 mics.
     */
    @Column(name = "suggested_quantity", nullable = false)
    @Builder.Default
    private Integer suggestedQuantity = 1;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;
}