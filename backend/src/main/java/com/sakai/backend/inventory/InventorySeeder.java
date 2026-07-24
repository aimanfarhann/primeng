package com.sakai.backend.inventory;

import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives every variant an initial stock level so the seeded storefront is
 * buyable. Idempotent: only variants without inventory are seeded.
 */
@Component
@Order(30)
public class InventorySeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(InventorySeeder.class);

    private final ProductVariantRepository variantRepository;
    private final InventoryItemRepository inventoryRepository;
    private final StockMovementRepository movementRepository;

    public InventorySeeder(ProductVariantRepository variantRepository,
                           InventoryItemRepository inventoryRepository,
                           StockMovementRepository movementRepository) {
        this.variantRepository = variantRepository;
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        int created = 0;
        for (ProductVariant variant : variantRepository.findAll()) {
            if (inventoryRepository.existsByVariantId(variant.getId())) {
                continue;
            }
            int quantity = 25 + Math.abs(variant.getSku().hashCode() % 76); // 25–100 units
            inventoryRepository.save(new InventoryItem(variant.getId(), quantity));
            movementRepository.save(new StockMovement(variant.getId(), StockMovementType.RECEIPT,
                    quantity, "SEED", null, "Initial stock", "system"));
            created++;
        }
        if (created > 0) {
            log.info("Seeded inventory for {} variants", created);
        }
    }
}
