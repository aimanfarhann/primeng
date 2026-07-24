package com.sakai.backend.catalog.csv;

import java.util.List;

/** Result shapes for product CSV import. */
public final class ProductCsvDtos {

    private ProductCsvDtos() {
    }

    /** Outcome for a single data row. {@code action} is CREATED, UPDATED, or ERROR. */
    public record RowResult(int line, String sku, String action, String message) {
    }

    public record ImportReport(boolean dryRun, boolean committed, int totalRows, int okRows, int errorRows,
                               int created, int updated, List<RowResult> rows) {
    }
}
