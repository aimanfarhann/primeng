package com.sakai.backend.report;

import com.sakai.backend.common.Csv;
import com.sakai.backend.report.SalesReportDtos.CategoryRow;
import com.sakai.backend.report.SalesReportDtos.DailyRow;
import com.sakai.backend.report.SalesReportDtos.ProductRow;
import com.sakai.backend.report.SalesReportDtos.SalesReport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assembles the admin sales report from the per-day aggregations. Net revenue is
 * gross paid revenue minus refunds; AOV is gross revenue over paid orders,
 * rounded HALF_UP to the sen.
 */
@Service
public class SalesReportService {

    private static final int TOP_PRODUCT_LIMIT = 10;

    private final ReportRepository reportRepository;

    public SalesReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Transactional(readOnly = true)
    public SalesReport sales(LocalDate from, LocalDate to) {
        Instant fromInstant = from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toInstant = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        Map<LocalDate, DayAccumulator> byDay = new TreeMap<>();
        for (Object[] row : reportRepository.dailyGross(fromInstant, toInstant)) {
            DayAccumulator day = byDay.computeIfAbsent(toLocalDate(row[0]), d -> new DayAccumulator());
            day.gross = toBig(row[1]);
            day.orders = toLong(row[2]);
        }
        for (Object[] row : reportRepository.dailyUnits(fromInstant, toInstant)) {
            byDay.computeIfAbsent(toLocalDate(row[0]), d -> new DayAccumulator()).units = toLong(row[1]);
        }
        // Refunds come from two paths: whole-order (Phase 8) and partial RMA (Phase 14).
        for (Object[] row : reportRepository.dailyOrderRefunds(fromInstant, toInstant)) {
            DayAccumulator day = byDay.computeIfAbsent(toLocalDate(row[0]), d -> new DayAccumulator());
            day.refunds = day.refunds.add(toBig(row[1]));
        }
        for (Object[] row : reportRepository.dailyReturnRefunds(fromInstant, toInstant)) {
            DayAccumulator day = byDay.computeIfAbsent(toLocalDate(row[0]), d -> new DayAccumulator());
            day.refunds = day.refunds.add(toBig(row[1]));
        }

        List<DailyRow> daily = new ArrayList<>();
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalRefunds = BigDecimal.ZERO;
        long totalOrders = 0;
        long totalUnits = 0;
        for (Map.Entry<LocalDate, DayAccumulator> entry : byDay.entrySet()) {
            DayAccumulator day = entry.getValue();
            BigDecimal net = day.gross.subtract(day.refunds);
            daily.add(new DailyRow(entry.getKey(), day.gross, day.refunds, net, day.orders, day.units,
                    averageOrderValue(day.gross, day.orders)));
            totalGross = totalGross.add(day.gross);
            totalRefunds = totalRefunds.add(day.refunds);
            totalOrders += day.orders;
            totalUnits += day.units;
        }

        List<ProductRow> topProducts = reportRepository.topProducts(fromInstant, toInstant, TOP_PRODUCT_LIMIT).stream()
                .map(row -> new ProductRow((String) row[0], (String) row[1], toLong(row[2]), toBig(row[3])))
                .toList();
        List<CategoryRow> byCategory = reportRepository.revenueByCategory(fromInstant, toInstant).stream()
                .map(row -> new CategoryRow((String) row[0], toLong(row[1]), toBig(row[2])))
                .toList();

        return new SalesReport(from, to, totalGross, totalRefunds, totalGross.subtract(totalRefunds),
                totalOrders, totalUnits, averageOrderValue(totalGross, totalOrders), daily, topProducts, byCategory);
    }

    /** Daily breakdown as CSV (the revenue/orders/units/AOV-by-day table). */
    public String toCsv(SalesReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append(Csv.line(List.of("date", "gross_revenue", "refunds", "net_revenue", "orders", "units", "aov")))
                .append('\n');
        for (DailyRow row : report.daily()) {
            sb.append(Csv.line(List.of(
                    row.date().toString(),
                    row.grossRevenue().toPlainString(),
                    row.refunds().toPlainString(),
                    row.netRevenue().toPlainString(),
                    Long.toString(row.orders()),
                    Long.toString(row.units()),
                    row.averageOrderValue().toPlainString()))).append('\n');
        }
        sb.append(Csv.line(List.of(
                "TOTAL",
                report.grossRevenue().toPlainString(),
                report.refunds().toPlainString(),
                report.netRevenue().toPlainString(),
                Long.toString(report.orders()),
                Long.toString(report.units()),
                report.averageOrderValue().toPlainString()))).append('\n');
        return sb.toString();
    }

    private BigDecimal averageOrderValue(BigDecimal gross, long orders) {
        if (orders == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return gross.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP);
    }

    private static final class DayAccumulator {
        private BigDecimal gross = BigDecimal.ZERO;
        private BigDecimal refunds = BigDecimal.ZERO;
        private long orders;
        private long units;
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        return LocalDate.parse(value.toString());
    }

    private static BigDecimal toBig(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal big) {
            return big;
        }
        return new BigDecimal(value.toString());
    }

    private static long toLong(Object value) {
        if (value == null) {
            return 0L;
        }
        return ((Number) value).longValue();
    }
}
