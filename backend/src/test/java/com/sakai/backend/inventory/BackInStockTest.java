package com.sakai.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.notification.NotificationOutboxRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Phase 12: a back-in-stock alert fires exactly once — when the variant's
 * available crosses 0 → positive — and not again on subsequent receipts.
 */
class BackInStockTest extends AbstractIntegrationTest {

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private StockAlertService stockAlertService;
    @Autowired
    private StockAlertRepository alertRepository;
    @Autowired
    private NotificationOutboxRepository outboxRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    private UUID seedVariantWithStock(int units) {
        Product product = productRepository.save(
                new Product("Restock " + UUID.randomUUID(), "restock-" + UUID.randomUUID(), null, null, "T"));
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "RS-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("20.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), units));
        return variant.getId();
    }

    @Test
    void alertFiresExactlyOnceWhenStockRecovers() {
        UUID variantId = seedVariantWithStock(0); // out of stock
        String email = "restock-" + UUID.randomUUID() + "@test.dev";
        stockAlertService.subscribe(variantId, email);

        // Available 0 → 5: the alert fires.
        inventoryService.receive(variantId, 5, "test");
        assertThat(outboxRepository.countByRecipientAndType(email, "BACK_IN_STOCK")).isEqualTo(1);
        assertThat(alertRepository.findByVariantIdAndEmail(variantId, email).orElseThrow().getStatus())
                .isEqualTo(StockAlert.Status.SENT);

        // A further receipt (5 → 10) is not a 0→positive crossing: no second email.
        inventoryService.receive(variantId, 5, "test");
        assertThat(outboxRepository.countByRecipientAndType(email, "BACK_IN_STOCK")).isEqualTo(1);
    }
}
