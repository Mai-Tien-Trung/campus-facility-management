package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.DashboardGranularity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Native aggregations for the admin lifecycle dashboard (borrow / repair / sale).
 */
@Repository
public class LifecycleDashboardQueryRepository {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String FULFILLED = "'BORROWED', 'RETURNING', 'RETURNED', 'OVERDUE'";

    @PersistenceContext
    private EntityManager entityManager;

    public record EquipmentCountRow(
            UUID equipmentId, String equipmentName, String categoryName,
            long requestCount, long unitCount) {}

    public record TimeBucketRow(OffsetDateTime periodStart, long requestCount, long unitCount) {}

    public record HourBucketRow(int hour, long requestCount, long unitCount) {}

    public record ResultUnits(long repaired, long unrepairable) {}

    public record SaleTotals(long soldUnits, BigDecimal revenue) {}

    public record EquipmentSoldRow(
            UUID equipmentId, String equipmentName, String categoryName,
            long unitCount, BigDecimal revenue) {}

    public record AgingRow(String name, String kind, long days, int quantity) {}

    public record SoldRow(
            UUID saleTicketId, String buyer, int quantity, BigDecimal salePrice, OffsetDateTime soldAt) {}

    public List<EquipmentCountRow> mostBorrowed(OffsetDateTime from, OffsetDateTime to, int limit) {
        Query query = entityManager.createNativeQuery("""
                SELECT e.id, e.name, c.name,
                       COUNT(DISTINCT r.id), COALESCE(SUM(d.quantity), 0)
                FROM borrow_request_lines d
                JOIN borrow_requests r ON r.id = d.request_id
                JOIN equipment e ON e.id = d.equipment_id
                LEFT JOIN equipment_categories c ON c.id = e.category_id
                WHERE r.deleted_at IS NULL
                  AND d.deleted_at IS NULL
                  AND e.deleted_at IS NULL
                  AND r.status IN (%s)
                  AND r.borrow_date >= :from
                  AND r.borrow_date < :to
                GROUP BY e.id, e.name, c.name
                ORDER BY COALESCE(SUM(d.quantity), 0) DESC, COUNT(DISTINCT r.id) DESC
                """.formatted(FULFILLED));
        bindRange(query, from, to);
        query.setMaxResults(limit);
        return mapEquipmentCounts(query.getResultList());
    }

    public List<EquipmentCountRow> leastBorrowed(OffsetDateTime from, OffsetDateTime to, int limit) {
        Query query = entityManager.createNativeQuery("""
                SELECT e.id, e.name, c.name,
                       COUNT(DISTINCT x.request_id), COALESCE(SUM(x.quantity), 0)
                FROM equipment e
                LEFT JOIN equipment_categories c ON c.id = e.category_id
                LEFT JOIN (
                    SELECT d.equipment_id, d.quantity, r.id AS request_id
                    FROM borrow_request_lines d
                    JOIN borrow_requests r ON r.id = d.request_id
                    WHERE d.deleted_at IS NULL
                      AND r.deleted_at IS NULL
                      AND r.status IN (%s)
                      AND r.borrow_date >= :from
                      AND r.borrow_date < :to
                ) x ON x.equipment_id = e.id
                WHERE e.deleted_at IS NULL
                GROUP BY e.id, e.name, c.name
                ORDER BY COALESCE(SUM(x.quantity), 0) ASC, COUNT(DISTINCT x.request_id) ASC, e.name ASC
                """.formatted(FULFILLED));
        bindRange(query, from, to);
        query.setMaxResults(limit);
        return mapEquipmentCounts(query.getResultList());
    }

    public List<TimeBucketRow> borrowTrend(
            OffsetDateTime from, OffsetDateTime to, DashboardGranularity granularity) {
        Query query = entityManager.createNativeQuery("""
                SELECT (date_trunc('%s', r.borrow_date AT TIME ZONE 'Asia/Ho_Chi_Minh')
                          AT TIME ZONE 'Asia/Ho_Chi_Minh'),
                       COUNT(DISTINCT r.id),
                       COALESCE(SUM(d.quantity), 0)
                FROM borrow_requests r
                JOIN borrow_request_lines d ON d.request_id = r.id
                WHERE r.deleted_at IS NULL
                  AND d.deleted_at IS NULL
                  AND r.status IN (%s)
                  AND r.borrow_date >= :from
                  AND r.borrow_date < :to
                GROUP BY 1
                ORDER BY 1
                """.formatted(truncUnit(granularity), FULFILLED));
        bindRange(query, from, to);
        return mapTimeBuckets(query.getResultList());
    }

    /**
     * Fulfilled borrows grouped by clock hour (0–23) of {@code borrow_date} in Asia/Ho_Chi_Minh.
     */
    public List<HourBucketRow> borrowByHourOfDay(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT EXTRACT(HOUR FROM r.borrow_date AT TIME ZONE 'Asia/Ho_Chi_Minh')::int,
                       COUNT(DISTINCT r.id),
                       COALESCE(SUM(d.quantity), 0)
                FROM borrow_requests r
                JOIN borrow_request_lines d ON d.request_id = r.id
                WHERE r.deleted_at IS NULL
                  AND d.deleted_at IS NULL
                  AND r.status IN (%s)
                  AND r.borrow_date >= :from
                  AND r.borrow_date < :to
                GROUP BY 1
                ORDER BY 1
                """.formatted(FULFILLED));
        bindRange(query, from, to);
        List<?> rows = query.getResultList();
        List<HourBucketRow> result = new ArrayList<>();
        for (Object raw : rows) {
            Object[] row = (Object[]) raw;
            result.add(new HourBucketRow((int) toLong(row[0]), toLong(row[1]), toLong(row[2])));
        }
        return result;
    }

    public long countFulfilledRequests(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT COUNT(*)
                FROM borrow_requests r
                WHERE r.deleted_at IS NULL
                  AND r.status IN (%s)
                  AND r.borrow_date >= :from
                  AND r.borrow_date < :to
                """.formatted(FULFILLED));
        bindRange(query, from, to);
        return toLong(query.getSingleResult());
    }

    public long sumFulfilledUnits(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT COALESCE(SUM(d.quantity), 0)
                FROM borrow_request_lines d
                JOIN borrow_requests r ON r.id = d.request_id
                WHERE r.deleted_at IS NULL
                  AND d.deleted_at IS NULL
                  AND r.status IN (%s)
                  AND r.borrow_date >= :from
                  AND r.borrow_date < :to
                """.formatted(FULFILLED));
        bindRange(query, from, to);
        return toLong(query.getSingleResult());
    }

    public ResultUnits repairResultUnits(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT
                  COALESCE(SUM(CASE WHEN i.line_status = 'REPAIRED' THEN i.quantity ELSE 0 END), 0),
                  COALESCE(SUM(CASE WHEN i.line_status = 'UNREPAIRABLE' THEN i.quantity ELSE 0 END), 0)
                FROM repair_ticket_items i
                JOIN repair_tickets t ON t.id = i.ticket_id
                WHERE t.deleted_at IS NULL
                  AND i.resolved_at IS NOT NULL
                  AND i.resolved_at >= :from
                  AND i.resolved_at < :to
                """);
        bindRange(query, from, to);
        Object[] row = (Object[]) query.getSingleResult();
        return new ResultUnits(toLong(row[0]), toLong(row[1]));
    }

    public Double averageRepairCloseDays(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT AVG(EXTRACT(EPOCH FROM (t.closed_at - t.created_at)) / 86400.0)
                FROM repair_tickets t
                WHERE t.deleted_at IS NULL
                  AND t.closed_at IS NOT NULL
                  AND t.closed_at >= :from
                  AND t.closed_at < :to
                """);
        bindRange(query, from, to);
        Object result = query.getSingleResult();
        if (result == null) {
            return null;
        }
        return ((Number) result).doubleValue();
    }

    public List<EquipmentCountRow> mostUnrepairable(OffsetDateTime from, OffsetDateTime to, int limit) {
        Query query = entityManager.createNativeQuery("""
                SELECT e.id, e.name, c.name,
                       COUNT(DISTINCT t.id), COALESCE(SUM(i.quantity), 0)
                FROM repair_ticket_items i
                JOIN repair_tickets t ON t.id = i.ticket_id
                JOIN equipment e ON e.id = i.equipment_id
                LEFT JOIN equipment_categories c ON c.id = e.category_id
                WHERE t.deleted_at IS NULL
                  AND i.line_status = 'UNREPAIRABLE'
                  AND i.resolved_at >= :from
                  AND i.resolved_at < :to
                GROUP BY e.id, e.name, c.name
                ORDER BY COALESCE(SUM(i.quantity), 0) DESC
                """);
        bindRange(query, from, to);
        query.setMaxResults(limit);
        return mapEquipmentCounts(query.getResultList());
    }

    public List<TimeBucketRow> repairTrend(OffsetDateTime from, OffsetDateTime to, DashboardGranularity granularity) {
        Query query = entityManager.createNativeQuery("""
                SELECT (date_trunc('%s', t.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')
                          AT TIME ZONE 'Asia/Ho_Chi_Minh'),
                       COUNT(DISTINCT t.id),
                       COALESCE(SUM(i.quantity), 0)
                FROM repair_tickets t
                LEFT JOIN repair_ticket_items i ON i.ticket_id = t.id
                WHERE t.deleted_at IS NULL
                  AND t.created_at >= :from
                  AND t.created_at < :to
                GROUP BY 1
                ORDER BY 1
                """.formatted(truncUnit(granularity)));
        bindRange(query, from, to);
        return mapTimeBuckets(query.getResultList());
    }

    public SaleTotals saleTotals(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT COALESCE(SUM(r.quantity), 0), COALESCE(SUM(r.sale_price), 0)
                FROM liquidation_records r
                WHERE r.sold_at >= :from
                  AND r.sold_at < :to
                """);
        bindRange(query, from, to);
        Object[] row = (Object[]) query.getSingleResult();
        return new SaleTotals(toLong(row[0]), toBigDecimal(row[1]));
    }

    public BigDecimal totalSaleRevenueAllTime() {
        Query query = entityManager.createNativeQuery("""
                SELECT COALESCE(SUM(r.sale_price), 0)
                FROM liquidation_records r
                """);
        return toBigDecimal(query.getSingleResult());
    }

    public long countCompletedSaleTickets(OffsetDateTime from, OffsetDateTime to) {
        Query query = entityManager.createNativeQuery("""
                SELECT COUNT(*)
                FROM sale_tickets t
                WHERE t.deleted_at IS NULL
                  AND t.status = 'COMPLETED'
                  AND COALESCE(t.sold_at, t.completed_at) >= :from
                  AND COALESCE(t.sold_at, t.completed_at) < :to
                """);
        bindRange(query, from, to);
        return toLong(query.getSingleResult());
    }

    public List<EquipmentSoldRow> mostSold(OffsetDateTime from, OffsetDateTime to, int limit) {
        Query query = entityManager.createNativeQuery("""
                SELECT e.id, e.name, c.name,
                       COALESCE(SUM(r.quantity), 0), COALESCE(SUM(r.sale_price), 0)
                FROM liquidation_records r
                JOIN equipment e ON e.id = r.equipment_id
                LEFT JOIN equipment_categories c ON c.id = e.category_id
                WHERE r.sold_at >= :from
                  AND r.sold_at < :to
                GROUP BY e.id, e.name, c.name
                ORDER BY COALESCE(SUM(r.quantity), 0) DESC
                """);
        bindRange(query, from, to);
        query.setMaxResults(limit);
        List<?> rows = query.getResultList();
        List<EquipmentSoldRow> result = new ArrayList<>();
        for (Object raw : rows) {
            Object[] row = (Object[]) raw;
            result.add(new EquipmentSoldRow(
                    toUuid(row[0]),
                    (String) row[1],
                    (String) row[2],
                    toLong(row[3]),
                    toBigDecimal(row[4])));
        }
        return result;
    }

    public List<TimeBucketRow> saleTrend(OffsetDateTime from, OffsetDateTime to, DashboardGranularity granularity) {
        Query query = entityManager.createNativeQuery("""
                SELECT (date_trunc('%s', r.sold_at AT TIME ZONE 'Asia/Ho_Chi_Minh')
                          AT TIME ZONE 'Asia/Ho_Chi_Minh'),
                       COUNT(*),
                       COALESCE(SUM(r.quantity), 0)
                FROM liquidation_records r
                WHERE r.sold_at >= :from
                  AND r.sold_at < :to
                GROUP BY 1
                ORDER BY 1
                """.formatted(truncUnit(granularity)));
        bindRange(query, from, to);
        return mapTimeBuckets(query.getResultList());
    }

    public List<AgingRow> forSaleAging(int limit) {
        Query query = entityManager.createNativeQuery("""
                SELECT name, kind, days, quantity FROM (
                    SELECT e.name AS name,
                           CONCAT('Serial · ', s.sku_code) AS kind,
                           GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (NOW() - s.updated_at)) / 86400)) AS days,
                           1 AS quantity
                    FROM equipment_skus s
                    JOIN equipment e ON e.id = s.equipment_id
                    WHERE e.deleted_at IS NULL
                      AND s.status = 'FOR_SALE'
                    UNION ALL
                    SELECT e.name AS name,
                           CONCAT('Số lượng ×', e.for_sale_quantity) AS kind,
                           GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (NOW() - e.updated_at)) / 86400)) AS days,
                           e.for_sale_quantity AS quantity
                    FROM equipment e
                    WHERE e.deleted_at IS NULL
                      AND e.management_type = 'BY_QUANTITY'
                      AND e.for_sale_quantity > 0
                ) aging
                ORDER BY days DESC
                """);
        query.setMaxResults(limit);
        List<?> rows = query.getResultList();
        List<AgingRow> result = new ArrayList<>();
        for (Object raw : rows) {
            Object[] row = (Object[]) raw;
            result.add(new AgingRow(
                    (String) row[0],
                    (String) row[1],
                    toLong(row[2]),
                    (int) toLong(row[3])));
        }
        return result;
    }

    public List<SoldRow> recentSold(OffsetDateTime from, OffsetDateTime to, int limit) {
        Query query = entityManager.createNativeQuery("""
                SELECT r.sale_ticket_id, r.buyer, r.quantity, r.sale_price, r.sold_at
                FROM liquidation_records r
                WHERE r.sold_at >= :from
                  AND r.sold_at < :to
                ORDER BY r.sold_at DESC
                """);
        bindRange(query, from, to);
        query.setMaxResults(limit);
        List<?> rows = query.getResultList();
        List<SoldRow> result = new ArrayList<>();
        for (Object raw : rows) {
            Object[] row = (Object[]) raw;
            result.add(new SoldRow(
                    toUuid(row[0]),
                    (String) row[1],
                    (int) toLong(row[2]),
                    toBigDecimal(row[3]),
                    toOffsetDateTime(row[4])));
        }
        return result;
    }

    private void bindRange(Query query, OffsetDateTime from, OffsetDateTime to) {
        query.setParameter("from", from);
        query.setParameter("to", to);
    }

    private String truncUnit(DashboardGranularity granularity) {
        return switch (granularity) {
            case DAY -> "day";
            case WEEK -> "week";
            case MONTH -> "month";
        };
    }

    @SuppressWarnings("unchecked")
    private List<EquipmentCountRow> mapEquipmentCounts(List<?> rows) {
        List<EquipmentCountRow> result = new ArrayList<>();
        for (Object raw : rows) {
            Object[] row = (Object[]) raw;
            result.add(new EquipmentCountRow(
                    toUuid(row[0]),
                    (String) row[1],
                    (String) row[2],
                    toLong(row[3]),
                    toLong(row[4])));
        }
        return result;
    }

    private List<TimeBucketRow> mapTimeBuckets(List<?> rows) {
        List<TimeBucketRow> result = new ArrayList<>();
        for (Object raw : rows) {
            Object[] row = (Object[]) raw;
            result.add(new TimeBucketRow(toOffsetDateTime(row[0]), toLong(row[1]), toLong(row[2])));
        }
        return result;
    }

    private UUID toUuid(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(value.toString());
    }

    private long toLong(Object value) {
        if (value == null) {
            return 0L;
        }
        return ((Number) value).longValue();
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }
        return BigDecimal.valueOf(((Number) value).doubleValue());
    }

    private OffsetDateTime toOffsetDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof OffsetDateTime odt) {
            return odt;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().atZone(ZONE).toOffsetDateTime();
        }
        if (value instanceof Instant instant) {
            return instant.atZone(ZONE).toOffsetDateTime();
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime.atZone(ZONE).toOffsetDateTime();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant().atZone(ZONE).toOffsetDateTime();
        }
        throw new IllegalArgumentException("Unsupported timestamp type: " + value.getClass());
    }
}
