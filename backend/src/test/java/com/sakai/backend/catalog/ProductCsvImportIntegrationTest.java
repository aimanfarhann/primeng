package com.sakai.backend.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.catalog.csv.ProductCsvDtos.ImportReport;
import com.sakai.backend.catalog.csv.ProductCsvDtos.RowResult;
import com.sakai.backend.catalog.csv.ProductCsvService;
import com.sakai.backend.inventory.InventoryItemRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Phase 15: bulk product import. The headline invariant — a dry run of a file
 * with one bad row reports the bad row and writes absolutely nothing.
 */
class ProductCsvImportIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ProductCsvService productCsvService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;
    @Autowired
    private CategoryRepository categoryRepository;

    private static final String HEADER =
            "sku,product_slug,product_name,price,category_slug,quantity_on_hand,status\n";

    private String uniqueCategory() {
        String slug = "cat-" + UUID.randomUUID();
        categoryRepository.save(new Category("Cat " + slug, slug, null, 0));
        return slug;
    }

    @Test
    void importOfAFileWithOneBadRowInDryRunReportsItAndWritesNothing() {
        String category = uniqueCategory();
        String goodA = "SKU-" + UUID.randomUUID();
        String goodB = "SKU-" + UUID.randomUUID();
        String bad = "SKU-" + UUID.randomUUID();
        String slugA = "p-" + UUID.randomUUID();
        String slugB = "p-" + UUID.randomUUID();
        String slugBad = "p-" + UUID.randomUUID();
        String csv = HEADER
                + goodA + "," + slugA + ",Alpha,10.00," + category + ",5,ACTIVE\n"
                + bad + "," + slugBad + ",Broken,not-a-number," + category + ",5,ACTIVE\n"
                + goodB + "," + slugB + ",Beta,20.00," + category + ",5,ACTIVE\n";

        long productsBefore = productRepository.count();
        long variantsBefore = variantRepository.count();

        ImportReport report = productCsvService.importCsv(csv, true);

        // Reports the bad row...
        assertThat(report.dryRun()).isTrue();
        assertThat(report.committed()).isFalse();
        assertThat(report.totalRows()).isEqualTo(3);
        assertThat(report.okRows()).isEqualTo(2);
        assertThat(report.errorRows()).isEqualTo(1);
        RowResult badRow = report.rows().stream().filter(r -> "ERROR".equals(r.action())).findFirst().orElseThrow();
        assertThat(badRow.sku()).isEqualTo(bad);
        assertThat(badRow.message().toLowerCase()).contains("price");

        // ...and writes absolutely nothing.
        assertThat(productRepository.count()).isEqualTo(productsBefore);
        assertThat(variantRepository.count()).isEqualTo(variantsBefore);
        assertThat(variantRepository.findBySku(goodA)).isEmpty();
        assertThat(variantRepository.findBySku(goodB)).isEmpty();
    }

    @Test
    void commitCreatesNewProductsAndReimportUpsertsBySku() {
        String category = uniqueCategory();
        String sku = "SKU-" + UUID.randomUUID();
        String slug = "p-" + UUID.randomUUID();
        String csv = HEADER + sku + "," + slug + ",Widget,15.50," + category + ",7,ACTIVE\n";

        ImportReport created = productCsvService.importCsv(csv, false);
        assertThat(created.committed()).isTrue();
        assertThat(created.created()).isEqualTo(1);
        assertThat(created.errorRows()).isZero();

        ProductVariant variant = variantRepository.findBySku(sku).orElseThrow();
        assertThat(inventoryRepository.findByVariantId(variant.getId()).orElseThrow().getQuantityOnHand()).isEqualTo(7);

        // Re-import the same SKU with a new price: updates in place, never duplicates.
        long variantsAfterCreate = variantRepository.count();
        String updateCsv = HEADER + sku + "," + slug + ",Widget Plus,18.00," + category + ",7,ACTIVE\n";
        ImportReport updated = productCsvService.importCsv(updateCsv, false);

        assertThat(updated.updated()).isEqualTo(1);
        assertThat(updated.created()).isZero();
        assertThat(variantRepository.count()).isEqualTo(variantsAfterCreate);
        assertThat(variantRepository.findBySku(sku).orElseThrow().getPrice()).isEqualByComparingTo("18.00");
    }

    @Test
    void unknownCategoryAndDuplicateSkuAreReportedAsErrors() {
        String category = uniqueCategory();
        String sku = "SKU-" + UUID.randomUUID();
        String csv = HEADER
                + sku + ",p-" + UUID.randomUUID() + ",One,10.00,does-not-exist,1,ACTIVE\n"
                + sku + ",p-" + UUID.randomUUID() + ",Two,10.00," + category + ",1,ACTIVE\n";

        ImportReport report = productCsvService.importCsv(csv, true);

        assertThat(report.errorRows()).isEqualTo(2);
        assertThat(report.rows().get(0).message().toLowerCase()).contains("category");
        assertThat(report.rows().get(1).message().toLowerCase()).contains("duplicate");
    }
}
