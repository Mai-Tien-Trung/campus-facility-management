package com.capstone.campus_facility_management.repository.projection;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Projection: một người mượn + số sự cố đã ghi nhận.
 */
public interface BorrowerIncidentSummaryProjection {

    UUID getUserId();

    long getIncidentCount();

    long getEquipmentCount();

    OffsetDateTime getLastOccurredAt();
}
