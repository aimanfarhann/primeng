package com.sakai.backend.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Response shapes for the admin sales report. All money is MYR. */
public final class SalesReportDtos {

    private SalesReportDtos() {
    }

    public record DailyRow(LocalDate date, BigDecimal grossRevenue, BigDecimal refunds, BigDecimal netRevenue,
                           long orders, long units, BigDecimal averageOrderValue) {
    }

    public record ProductRow(String productName, String sku, long units, BigDecimal revenue) {
    }

    public record CategoryRow(String category, long units, BigDecimal revenue) {
    }

    public record SalesReport(LocalDate from, LocalDate to, BigDecimal grossRevenue, BigDecimal refunds,
                              BigDecimal netRevenue, long orders, long units, BigDecimal averageOrderValue,
                              List<DailyRow> daily, List<ProductRow> topProducts, List<CategoryRow> byCategory) {
    }
}
