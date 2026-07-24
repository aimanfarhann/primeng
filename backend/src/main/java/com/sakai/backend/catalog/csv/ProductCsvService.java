package com.sakai.backend.catalog.csv;

import com.sakai.backend.catalog.Category;
import com.sakai.backend.catalog.CategoryRepository;
import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductStatus;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.catalog.csv.ProductCsvDtos.ImportReport;
import com.sakai.backend.catalog.csv.ProductCsvDtos.RowResult;
import com.sakai.backend.common.Csv;
import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.inventory.InventoryItemRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bulk product import/export as CSV, one product + one variant per row keyed by
 * SKU. A dry run validates every row and writes nothing; a commit applies each
 * valid row in its own transaction (all-or-nothing per product). Rows are
 * upserted by SKU. Stock is only set when a brand-new variant is created;
 * existing stock is managed on the inventory screens.
 */
@Service
public class ProductCsvService {

    static final List<String> COLUMNS = List.of("sku", "product_slug", "product_name", "description", "brand",
            "category_slug", "status", "attributes", "price", "compare_at_price", "weight_grams", "active",
            "quantity_on_hand");
    private static final Set<String> REQUIRED_HEADERS = Set.of("sku", "product_slug", "product_name", "price");

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryRepository categoryRepository;
    private final InventoryItemRepository inventoryRepository;
    private final ProductCsvWriter writer;

    public ProductCsvService(ProductRepository productRepository, ProductVariantRepository variantRepository,
                             CategoryRepository categoryRepository, InventoryItemRepository inventoryRepository,
                             ProductCsvWriter writer) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.categoryRepository = categoryRepository;
        this.inventoryRepository = inventoryRepository;
        this.writer = writer;
    }

    private record Validated(ProductCsvRow row, String error) {
    }

    /**
     * Validates, and on a commit applies, a product CSV. A dry run never writes.
     * On commit, only rows that pass validation are written; a row whose write
     * fails is reported as an error and leaves no partial product behind.
     */
    public ImportReport importCsv(String content, boolean dryRun) {
        List<List<String>> rows = Csv.parse(content);
        if (rows.isEmpty()) {
            throw new BadRequestException("The CSV file is empty");
        }
        Map<String, Integer> header = readHeader(rows.get(0));

        List<RowResult> results = new ArrayList<>();
        int ok = 0;
        int errors = 0;
        int created = 0;
        int updated = 0;
        Set<String> seenSkus = new HashSet<>();

        for (int i = 1; i < rows.size(); i++) {
            int lineNumber = i + 1; // 1-based, header is line 1
            Validated validated = validate(rows.get(i), header, lineNumber, seenSkus);
            if (validated.error() != null) {
                results.add(new RowResult(lineNumber, cell(rows.get(i), header, "sku"), "ERROR", validated.error()));
                errors++;
                continue;
            }
            ok++;
            if (dryRun) {
                results.add(new RowResult(lineNumber, validated.row().sku(), "OK", "Valid"));
                continue;
            }
            try {
                String action = writer.writeRow(validated.row());
                results.add(new RowResult(lineNumber, validated.row().sku(), action, "Saved"));
                if ("CREATED".equals(action)) {
                    created++;
                } else {
                    updated++;
                }
            } catch (RuntimeException writeFailure) {
                errors++;
                ok--;
                results.add(new RowResult(lineNumber, validated.row().sku(), "ERROR",
                        "Write failed: " + rootMessage(writeFailure)));
            }
        }
        return new ImportReport(dryRun, !dryRun, rows.size() - 1, ok, errors, created, updated, results);
    }

    @Transactional(readOnly = true)
    public String exportCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append(Csv.line(COLUMNS)).append('\n');
        for (ProductVariant variant : variantRepository.findAll()) {
            Product product = productRepository.findById(variant.getProductId()).orElse(null);
            if (product == null) {
                continue;
            }
            int onHand = inventoryRepository.findByVariantId(variant.getId())
                    .map(item -> item.getQuantityOnHand()).orElse(0);
            sb.append(Csv.line(List.of(
                    variant.getSku(),
                    product.getSlug(),
                    product.getName(),
                    nullToEmpty(product.getDescription()),
                    nullToEmpty(product.getBrand()),
                    categorySlug(product.getCategoryId()),
                    product.getStatus().name(),
                    encodeAttributes(variant.getAttributes()),
                    variant.getPrice().toPlainString(),
                    variant.getCompareAtPrice() == null ? "" : variant.getCompareAtPrice().toPlainString(),
                    Integer.toString(variant.getWeightGrams()),
                    Boolean.toString(variant.isActive()),
                    Integer.toString(onHand)))).append('\n');
        }
        return sb.toString();
    }

    // ---- Validation ----

    private Map<String, Integer> readHeader(List<String> headerRow) {
        Map<String, Integer> header = new HashMap<>();
        for (int i = 0; i < headerRow.size(); i++) {
            header.put(headerRow.get(i).trim().toLowerCase(Locale.ROOT), i);
        }
        List<String> missing = REQUIRED_HEADERS.stream().filter(h -> !header.containsKey(h)).sorted().toList();
        if (!missing.isEmpty()) {
            throw new BadRequestException("CSV header is missing required columns: " + String.join(", ", missing));
        }
        return header;
    }

    private Validated validate(List<String> row, Map<String, Integer> header, int line, Set<String> seenSkus) {
        String sku = cell(row, header, "sku");
        if (sku.isBlank()) {
            return error("sku is required");
        }
        if (!seenSkus.add(sku)) {
            return error("duplicate sku '" + sku + "' in file");
        }
        String slug = cell(row, header, "product_slug");
        if (slug.isBlank()) {
            return error("product_slug is required");
        }
        String name = cell(row, header, "product_name");
        if (name.isBlank()) {
            return error("product_name is required");
        }

        BigDecimal price;
        try {
            price = new BigDecimal(cell(row, header, "price").trim());
        } catch (NumberFormatException e) {
            return error("price is not a valid number");
        }
        if (price.signum() < 0) {
            return error("price cannot be negative");
        }

        BigDecimal compareAt = null;
        String compareRaw = cell(row, header, "compare_at_price").trim();
        if (!compareRaw.isEmpty()) {
            try {
                compareAt = new BigDecimal(compareRaw);
            } catch (NumberFormatException e) {
                return error("compare_at_price is not a valid number");
            }
            if (compareAt.signum() < 0) {
                return error("compare_at_price cannot be negative");
            }
        }

        int weightGrams = 0;
        String weightRaw = cell(row, header, "weight_grams").trim();
        if (!weightRaw.isEmpty()) {
            try {
                weightGrams = Integer.parseInt(weightRaw);
            } catch (NumberFormatException e) {
                return error("weight_grams is not a valid integer");
            }
            if (weightGrams < 0) {
                return error("weight_grams cannot be negative");
            }
        }

        Integer quantityOnHand = null;
        String qohRaw = cell(row, header, "quantity_on_hand").trim();
        if (!qohRaw.isEmpty()) {
            try {
                quantityOnHand = Integer.parseInt(qohRaw);
            } catch (NumberFormatException e) {
                return error("quantity_on_hand is not a valid integer");
            }
            if (quantityOnHand < 0) {
                return error("quantity_on_hand cannot be negative");
            }
        }

        boolean active = true;
        String activeRaw = cell(row, header, "active").trim();
        if (!activeRaw.isEmpty()) {
            if (!activeRaw.equalsIgnoreCase("true") && !activeRaw.equalsIgnoreCase("false")) {
                return error("active must be true or false");
            }
            active = Boolean.parseBoolean(activeRaw);
        }

        ProductStatus status = ProductStatus.DRAFT;
        String statusRaw = cell(row, header, "status").trim();
        if (!statusRaw.isEmpty()) {
            try {
                status = ProductStatus.valueOf(statusRaw.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return error("status must be one of DRAFT, ACTIVE, ARCHIVED");
            }
        }

        Map<String, String> attributes;
        try {
            attributes = parseAttributes(cell(row, header, "attributes"));
        } catch (IllegalArgumentException e) {
            return error(e.getMessage());
        }

        UUID categoryId = null;
        String categoryName = null;
        String categorySlug = cell(row, header, "category_slug").trim();
        if (!categorySlug.isEmpty()) {
            Category category = categoryRepository.findBySlug(categorySlug).orElse(null);
            if (category == null) {
                return error("unknown category_slug '" + categorySlug + "'");
            }
            categoryId = category.getId();
            categoryName = category.getName();
        }

        return new Validated(new ProductCsvRow(line, sku, slug, name,
                emptyToNull(cell(row, header, "description")), emptyToNull(cell(row, header, "brand")),
                categoryId, categoryName, status, attributes, price, compareAt, weightGrams, active, quantityOnHand),
                null);
    }

    private Map<String, String> parseAttributes(String raw) {
        Map<String, String> attributes = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return attributes;
        }
        for (String pair : raw.split(";")) {
            if (pair.isBlank()) {
                continue;
            }
            int eq = pair.indexOf('=');
            if (eq < 0) {
                throw new IllegalArgumentException("attribute '" + pair.trim() + "' must be key=value");
            }
            attributes.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }
        return attributes;
    }

    private String encodeAttributes(Map<String, String> attributes) {
        List<String> pairs = new ArrayList<>();
        attributes.forEach((k, v) -> pairs.add(k + "=" + v));
        return String.join(";", pairs);
    }

    private String categorySlug(UUID categoryId) {
        return categoryId == null ? ""
                : categoryRepository.findById(categoryId).map(Category::getSlug).orElse("");
    }

    private Validated error(String message) {
        return new Validated(null, message);
    }

    private String cell(List<String> row, Map<String, Integer> header, String column) {
        Integer index = header.get(column);
        if (index == null || index >= row.size()) {
            return "";
        }
        return row.get(index);
    }

    private String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
