package com.sakai.backend.inventory;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryAdminService {

    public record InventoryRow(UUID variantId, String sku, String productName, int onHand, int reserved, int available) {
    }

    public record LowStockRow(UUID variantId, String sku, String productName, int available, int threshold) {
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
        return inventoryRepository.findAll(pageable).map(this::toRow);
    }

    @Transactional(readOnly = true)
    public List<LowStockRow> lowStock() {
        return inventoryRepository.findLowStock().stream().map(item -> {
            VariantLabel label = resolveLabel(item.getVariantId());
            return new LowStockRow(item.getVariantId(), label.sku(), label.productName(),
                    item.getAvailable(), item.getLowStockThreshold());
        }).toList();
    }

    public InventoryRow adjust(UUID variantId, int delta, String note, String adminEmail) {
        inventoryService.adjust(variantId, delta, note, adminEmail);
        return toRow(inventoryService.getByVariant(variantId));
    }

    private InventoryRow toRow(InventoryItem item) {
        VariantLabel label = resolveLabel(item.getVariantId());
        return new InventoryRow(item.getVariantId(), label.sku(), label.productName(),
                item.getQuantityOnHand(), item.getQuantityReserved(), item.getAvailable());
    }

    private record VariantLabel(String sku, String productName) {
    }

    private VariantLabel resolveLabel(UUID variantId) {
        ProductVariant variant = variantRepository.findById(variantId).orElse(null);
        if (variant == null) {
            return new VariantLabel("?", "?");
        }
        Product product = productRepository.findById(variant.getProductId()).orElse(null);
        return new VariantLabel(variant.getSku(), product != null ? product.getName() : "?");
    }
}
