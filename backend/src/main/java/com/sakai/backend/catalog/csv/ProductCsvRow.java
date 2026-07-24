package com.sakai.backend.catalog.csv;

import com.sakai.backend.catalog.ProductStatus;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/** A validated, typed product-import row (one product + one variant, keyed by SKU). */
record ProductCsvRow(
        int line,
        String sku,
        String slug,
        String name,
        String description,
        String brand,
        UUID categoryId,
        String categoryName,
        ProductStatus status,
        Map<String, String> attributes,
        BigDecimal price,
        BigDecimal compareAtPrice,
        int weightGrams,
        boolean active,
        Integer quantityOnHand) {
}
