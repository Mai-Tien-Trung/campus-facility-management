package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.DashboardGranularity;
import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.BorrowDashboardStats;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.EquipmentSoldStatResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.EquipmentStatResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.ForSaleAgingResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.HourBucketStatResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.LifecycleDashboardResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.RepairDashboardStats;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.RepairQueueItemResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.SaleDashboardStats;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.SoldRecordSummaryResponse;
import com.capstone.campus_facility_management.dto.response.lifecycleDashboard.TimeBucketStatResponse;
import com.capstone.campus_facility_management.entity.RepairTicket;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.LifecycleDashboardQueryRepository;
import com.capstone.campus_facility_management.repository.LifecycleDashboardQueryRepository.EquipmentCountRow;
import com.capstone.campus_facility_management.repository.LifecycleDashboardQueryRepository.HourBucketRow;
import com.capstone.campus_facility_management.repository.LifecycleDashboardQueryRepository.TimeBucketRow;
import com.capstone.campus_facility_management.repository.RepairTicketRepository;
import com.capstone.campus_facility_management.repository.SaleTicketRepository;
import com.capstone.campus_facility_management.service.LifecycleDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LifecycleDashboardServiceImpl implements LifecycleDashboardService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final int DEFAULT_RANGE_DAYS = 90;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 20;

    private final LifecycleDashboardQueryRepository queryRepository;
    private final BorrowRequestRepository borrowRequestRepository;
    private final RepairTicketRepository repairTicketRepository;
    private final SaleTicketRepository saleTicketRepository;
    private final EquipmentSkuRepository equipmentSkuRepository;
    private final EquipmentRepository equipmentRepository;

    @Override
    @Transactional(readOnly = true)
    public LifecycleDashboardResponse getDashboard(
            OffsetDateTime from,
            OffsetDateTime to,
            DashboardGranularity granularity,
            int limit) {

        DashboardGranularity grain = granularity == null ? DashboardGranularity.WEEK : granularity;
        int safeLimit = Math.clamp(limit, MIN_LIMIT, MAX_LIMIT);

        ZonedDateTime now = ZonedDateTime.now(ZONE);
        OffsetDateTime rangeTo = to != null ? to : now.toOffsetDateTime();
        OffsetDateTime rangeFrom = from != null
                ? from
                : now.minusDays(DEFAULT_RANGE_DAYS).toOffsetDateTime();

        if (!rangeFrom.isBefore(rangeTo)) {
            throw new BadRequestException("Khoảng thời gian không hợp lệ: from phải trước to.");
        }

        OffsetDateTime todayStart = now.toLocalDate().atStartOfDay(ZONE).toOffsetDateTime();
        OffsetDateTime weekStart = now.toLocalDate().with(DayOfWeek.MONDAY).atStartOfDay(ZONE).toOffsetDateTime();
        OffsetDateTime monthStart = now.toLocalDate().withDayOfMonth(1).atStartOfDay(ZONE).toOffsetDateTime();

        return LifecycleDashboardResponse.builder()
                .from(rangeFrom)
                .to(rangeTo)
                .granularity(grain.name())
                .borrow(buildBorrow(rangeFrom, rangeTo, grain, safeLimit, todayStart, weekStart, monthStart, rangeTo))
                .repair(buildRepair(rangeFrom, rangeTo, grain, safeLimit))
                .sale(buildSale(rangeFrom, rangeTo, grain, safeLimit))
                .build();
    }

    private BorrowDashboardStats buildBorrow(
            OffsetDateTime from,
            OffsetDateTime to,
            DashboardGranularity grain,
            int limit,
            OffsetDateTime todayStart,
            OffsetDateTime weekStart,
            OffsetDateTime monthStart,
            OffsetDateTime now) {

        List<TimeBucketRow> trendRows = queryRepository.borrowTrend(from, to, grain);
        List<TimeBucketStatResponse> trend = fillBuckets(from, to, grain, trendRows);
        TimeBucketStatResponse peakDay = peakOf(
                queryRepository.borrowTrend(from, to, DashboardGranularity.DAY), DashboardGranularity.DAY);
        TimeBucketStatResponse peakWeek = peakOf(
                queryRepository.borrowTrend(from, to, DashboardGranularity.WEEK), DashboardGranularity.WEEK);
        TimeBucketStatResponse peakMonth = peakOf(
                queryRepository.borrowTrend(from, to, DashboardGranularity.MONTH), DashboardGranularity.MONTH);
        TimeBucketStatResponse peakPeriod = switch (grain) {
            case DAY -> peakDay;
            case WEEK -> peakWeek;
            case MONTH -> peakMonth;
        };
        List<HourBucketStatResponse> hourOfDay = fillHours(queryRepository.borrowByHourOfDay(from, to));
        HourBucketStatResponse peakHourWindow = peakTwoHourWindow(hourOfDay);

        return BorrowDashboardStats.builder()
                .totalRequests(queryRepository.countFulfilledRequests(from, to))
                .totalUnits(queryRepository.sumFulfilledUnits(from, to))
                .requestsToday(queryRepository.countFulfilledRequests(todayStart, now))
                .requestsThisWeek(queryRepository.countFulfilledRequests(weekStart, now))
                .requestsThisMonth(queryRepository.countFulfilledRequests(monthStart, now))
                .pendingRequests(borrowRequestRepository.countByStatus(BorrowStatus.PENDING))
                .overdueRequests(borrowRequestRepository.countByStatus(BorrowStatus.OVERDUE))
                .mostBorrowed(toEquipmentStats(queryRepository.mostBorrowed(from, to, limit)))
                .leastBorrowed(toEquipmentStats(queryRepository.leastBorrowed(from, to, limit)))
                .trend(trend)
                .peakDay(peakDay)
                .peakWeek(peakWeek)
                .peakMonth(peakMonth)
                .peakPeriod(peakPeriod)
                .hourOfDay(hourOfDay)
                .peakHourWindow(peakHourWindow)
                .build();
    }

    private RepairDashboardStats buildRepair(
            OffsetDateTime from, OffsetDateTime to, DashboardGranularity grain, int limit) {

        var resultUnits = queryRepository.repairResultUnits(from, to);
        long terminal = resultUnits.repaired() + resultUnits.unrepairable();
        double successRate = terminal == 0
                ? 0
                : round2((double) resultUnits.repaired() / terminal * 100);

        Double avgDays = queryRepository.averageRepairCloseDays(from, to);
        if (avgDays != null) {
            avgDays = round2(avgDays);
        }

        List<RepairTicket> highPriority = repairTicketRepository.findByPriorityAndStatusIn(
                RepairTicketPriority.HIGH,
                List.of(RepairTicketStatus.OPEN, RepairTicketStatus.IN_REPAIR),
                PageRequest.of(0, 5, Sort.by(Sort.Direction.ASC, "createdAt")));

        return RepairDashboardStats.builder()
                .openTickets(repairTicketRepository.countByStatus(RepairTicketStatus.OPEN))
                .inRepairTickets(repairTicketRepository.countByStatus(RepairTicketStatus.IN_REPAIR))
                .closedTickets(repairTicketRepository.countByStatus(RepairTicketStatus.CLOSED))
                .repairedUnits(resultUnits.repaired())
                .unrepairableUnits(resultUnits.unrepairable())
                .successRate(successRate)
                .averageCloseDays(avgDays)
                .mostUnrepairable(toEquipmentStats(queryRepository.mostUnrepairable(from, to, limit)))
                .highPriorityOpen(highPriority.stream().map(this::toQueueItem).toList())
                .trend(fillBuckets(from, to, grain, queryRepository.repairTrend(from, to, grain)))
                .build();
    }

    private SaleDashboardStats buildSale(
            OffsetDateTime from, OffsetDateTime to, DashboardGranularity grain, int limit) {

        var totals = queryRepository.saleTotals(from, to);

        return SaleDashboardStats.builder()
                .pendingSerialUnits(equipmentSkuRepository.countByStatus(SkuStatus.FOR_SALE))
                .pendingQuantityUnits(equipmentRepository.sumForSaleQuantity())
                .openTickets(saleTicketRepository.countByStatus(SaleTicketStatus.OPEN))
                .completedTicketsInRange(queryRepository.countCompletedSaleTickets(from, to))
                .soldUnits(totals.soldUnits())
                .revenue(totals.revenue() == null ? BigDecimal.ZERO : totals.revenue())
                .totalRevenue(queryRepository.totalSaleRevenueAllTime())
                .aging(queryRepository.forSaleAging(5).stream()
                        .map(row -> ForSaleAgingResponse.builder()
                                .name(row.name())
                                .kind(row.kind())
                                .days(row.days())
                                .quantity(row.quantity())
                                .build())
                        .toList())
                .mostSold(queryRepository.mostSold(from, to, limit).stream()
                        .map(row -> EquipmentSoldStatResponse.builder()
                                .equipmentId(row.equipmentId())
                                .equipmentName(row.equipmentName())
                                .categoryName(row.categoryName())
                                .unitCount(row.unitCount())
                                .revenue(row.revenue())
                                .build())
                        .toList())
                .recentSold(queryRepository.recentSold(from, to, 5).stream()
                        .map(row -> SoldRecordSummaryResponse.builder()
                                .saleTicketId(row.saleTicketId())
                                .buyer(row.buyer())
                                .quantity(row.quantity())
                                .salePrice(row.salePrice())
                                .soldAt(row.soldAt())
                                .build())
                        .toList())
                .trend(fillBuckets(from, to, grain, queryRepository.saleTrend(from, to, grain)))
                .build();
    }

    private List<EquipmentStatResponse> toEquipmentStats(List<EquipmentCountRow> rows) {
        return rows.stream()
                .map(row -> EquipmentStatResponse.builder()
                        .equipmentId(row.equipmentId())
                        .equipmentName(row.equipmentName())
                        .categoryName(row.categoryName())
                        .requestCount(row.requestCount())
                        .unitCount(row.unitCount())
                        .build())
                .toList();
    }

    private RepairQueueItemResponse toQueueItem(RepairTicket ticket) {
        return RepairQueueItemResponse.builder()
                .id(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .title(ticket.getTitle())
                .status(ticket.getStatus())
                .priority(ticket.getPriority())
                .createdAt(ticket.getCreatedAt())
                .build();
    }

    private List<HourBucketStatResponse> fillHours(List<HourBucketRow> rows) {
        Map<Integer, HourBucketRow> byHour = rows == null
                ? Map.of()
                : rows.stream().collect(Collectors.toMap(
                        HourBucketRow::hour, Function.identity(), (left, right) -> left));
        List<HourBucketStatResponse> filled = new ArrayList<>(24);
        for (int hour = 0; hour < 24; hour++) {
            HourBucketRow row = byHour.get(hour);
            filled.add(hourBucket(
                    hour,
                    hour + 1,
                    row == null ? 0 : row.requestCount(),
                    row == null ? 0 : row.unitCount()));
        }
        return filled;
    }

    private HourBucketStatResponse peakTwoHourWindow(List<HourBucketStatResponse> hours) {
        HourBucketStatResponse best = null;
        for (int hour = 0; hour <= 22; hour++) {
            long requestCount = hours.get(hour).getRequestCount() + hours.get(hour + 1).getRequestCount();
            long unitCount = hours.get(hour).getUnitCount() + hours.get(hour + 1).getUnitCount();
            if (requestCount == 0 && unitCount == 0) {
                continue;
            }
            if (best == null
                    || requestCount > best.getRequestCount()
                    || (requestCount == best.getRequestCount() && unitCount > best.getUnitCount())) {
                best = hourBucket(hour, hour + 2, requestCount, unitCount);
            }
        }
        return best;
    }

    private HourBucketStatResponse hourBucket(int startHour, int endHour, long requestCount, long unitCount) {
        return HourBucketStatResponse.builder()
                .startHour(startHour)
                .endHour(endHour)
                .periodLabel(hourLabel(startHour, endHour))
                .requestCount(requestCount)
                .unitCount(unitCount)
                .build();
    }

    private static String hourLabel(int startHour, int endHour) {
        int displayEnd = endHour == 24 ? 24 : endHour;
        return "%02d:00 – %02d:00".formatted(startHour, displayEnd);
    }

    private TimeBucketStatResponse peakOf(List<TimeBucketRow> rows, DashboardGranularity grain) {
        return rows.stream()
                .max(Comparator
                        .comparingLong(TimeBucketRow::requestCount)
                        .thenComparingLong(TimeBucketRow::unitCount))
                .filter(row -> row.requestCount() > 0 || row.unitCount() > 0)
                .map(row -> toBucket(row, grain))
                .orElse(null);
    }

    private List<TimeBucketStatResponse> fillBuckets(
            OffsetDateTime from,
            OffsetDateTime to,
            DashboardGranularity grain,
            List<TimeBucketRow> rows) {

        Map<OffsetDateTime, TimeBucketRow> byStart = rows.stream()
                .filter(row -> row.periodStart() != null)
                .collect(Collectors.toMap(
                        row -> truncate(row.periodStart(), grain),
                        Function.identity(),
                        (left, right) -> left));

        List<TimeBucketStatResponse> filled = new ArrayList<>();
        ZonedDateTime cursor = truncate(from, grain).atZoneSameInstant(ZONE);
        ZonedDateTime end = to.atZoneSameInstant(ZONE);

        while (cursor.isBefore(end)) {
            OffsetDateTime start = cursor.toOffsetDateTime();
            TimeBucketRow row = byStart.get(start);
            if (row == null) {
                filled.add(TimeBucketStatResponse.builder()
                        .periodLabel(labelOf(start, grain))
                        .periodStart(start)
                        .requestCount(0)
                        .unitCount(0)
                        .build());
            } else {
                filled.add(toBucket(row, grain));
            }
            cursor = switch (grain) {
                case DAY -> cursor.plusDays(1);
                case WEEK -> cursor.plusWeeks(1);
                case MONTH -> cursor.plusMonths(1);
            };
        }
        return filled;
    }

    private TimeBucketStatResponse toBucket(TimeBucketRow row, DashboardGranularity grain) {
        OffsetDateTime start = truncate(row.periodStart(), grain);
        return TimeBucketStatResponse.builder()
                .periodLabel(labelOf(start, grain))
                .periodStart(start)
                .requestCount(row.requestCount())
                .unitCount(row.unitCount())
                .build();
    }

    private OffsetDateTime truncate(OffsetDateTime value, DashboardGranularity grain) {
        ZonedDateTime zoned = value.atZoneSameInstant(ZONE);
        ZonedDateTime truncated = switch (grain) {
            case DAY -> zoned.toLocalDate().atStartOfDay(ZONE);
            case WEEK -> zoned.toLocalDate().with(DayOfWeek.MONDAY).atStartOfDay(ZONE);
            case MONTH -> zoned.toLocalDate().withDayOfMonth(1).atStartOfDay(ZONE);
        };
        return truncated.toOffsetDateTime();
    }

    private String labelOf(OffsetDateTime start, DashboardGranularity grain) {
        ZonedDateTime zoned = start.atZoneSameInstant(ZONE);
        return switch (grain) {
            case DAY -> zoned.format(DAY_LABEL);
            case WEEK -> "Tuần " + zoned.format(DAY_LABEL);
            case MONTH -> zoned.format(MONTH_LABEL);
        };
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
