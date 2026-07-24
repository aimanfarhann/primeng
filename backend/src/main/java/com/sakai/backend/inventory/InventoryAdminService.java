package com.sakai.backend.inventory;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryAdminService {

    public record InventoryRow(UUID variantId, String sku, String productName, int onHand, int reserved, int available) {
    }

    private final InventoryItemRepository inventoryRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final InventoryService inventoryService;

    public InventoryAdminService(InventoryItemRepository inventoryRepository, ProductVariantRepository variantRepository,
                                 ProductRepository productRepository, InventoryService inventoryService) {
        this.inventoryRepository = inventoryRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.inventoryService = inventoryService;
    }

    @Transactional(readOnly = true)
    public Page<InventoryRow> list(Pageable pageable) {
        return inventoryRepository.findAll(pageable).map(item -> {
            ProductVariant variant = variantRepository.findById(item.getVariantId()).orElse(null);
            String sku = variant != null ? variant.getSku() : "?";
            String productName = "?";
            if (variant != null) {
                Product product = productRepository.findById(variant.getProductId()).orElse(null);
                if (product != null) {
                    productName = product.getName();
                }
            }
            return new InventoryRow(item.getVariantId(), sku, productName,
                    item.getQuantityOnHand(), item.getQuantityReserved(), item.getAvailable());
        });
    }

    public InventoryRow adjust(UUID variantId, int delta, String note, String adminEmail) {
        inventoryService.adjust(variantId, delta, note, adminEmail);
        InventoryItem item = inventoryService.getByVariant(variantId);
        ProductVariant variant = variantRepository.findById(variantId).orElse(null);
        String sku = variant != null ? variant.getSku() : "?";
        String productName = "?";
        if (variant != null) {
            Product product = productRepository.findById(variant.getProductId()).orElse(null);
            if (product != null) {
                productName = product.getName();
            }
        }
        return new InventoryRow(variantId, sku, productName,
                item.getQuantityOnHand(), item.getQuantityReserved(), item.getAvailable());
    }
}
