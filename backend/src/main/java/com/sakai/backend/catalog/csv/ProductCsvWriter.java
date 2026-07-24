package com.sakai.backend.catalog.csv;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductStatus;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.inventory.InventoryItem;
import com.sakai.backend.inventory.InventoryItemRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies one validated import row in its own transaction so a failure rolls
 * back only that product (all-or-nothing per product), leaving the rest of the
 * import intact. Upserts the variant by its SKU.
 */
@Component
public class ProductCsvWriter {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final InventoryItemRepository inventoryRepository;

    public ProductCsvWriter(ProductRepository productRepository, ProductVariantRepository variantRepository,
                            InventoryItemRepository inventoryRepository) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.inventoryRepository = inventoryRepository;
    }

    /** @return "CREATED" when a new variant was added, "UPDATED" when an existing SKU was updated. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String writeRow(ProductCsvRow row) {
        ProductVariant existing = variantRepository.findBySku(row.sku()).orElse(null);
        if (existing != null) {
            Product product = productRepository.findById(existing.getProductId()).orElseThrow();
            applyProduct(product, row);
            productRepository.save(product);
            applyVariant(existing, row);
            variantRepository.save(existing);
            recomputeMinPrice(product);
            return "UPDATED";
        }

        Product product = productRepository.findBySlug(row.slug()).orElseGet(
                () -> new Product(row.name(), row.slug(), row.description(), row.categoryId(), row.brand()));
        applyProduct(product, row);
        productRepository.save(product);

        ProductVariant variant = new ProductVariant(product.getId(), row.sku(), row.attributes(),
                row.price(), row.compareAtPrice(), row.weightGrams());
        variant.setActive(row.active());
        variantRepository.save(variant);
        if (!inventoryRepository.existsByVariantId(variant.getId())) {
            inventoryRepository.save(new InventoryItem(variant.getId(),
                    row.quantityOnHand() == null ? 0 : row.quantityOnHand()));
        }
        recomputeMinPrice(product);
        return "CREATED";
    }

    private void applyProduct(Product product, ProductCsvRow row) {
        product.setName(row.name());
        product.setDescription(row.description());
        product.setBrand(row.brand());
        product.setCategoryId(row.categoryId());
        product.setCategoryName(row.categoryName());
        if (row.status() == ProductStatus.ACTIVE) {
            product.activate();
        } else {
            product.setStatus(row.status());
        }
    }

    private void applyVariant(ProductVariant variant, ProductCsvRow row) {
        variant.setAttributes(row.attributes());
        variant.setPrice(row.price());
        variant.setCompareAtPrice(row.compareAtPrice());
        variant.setWeightGrams(row.weightGrams());
        variant.setActive(row.active());
    }

    private void recomputeMinPrice(Product product) {
        BigDecimal min = variantRepository.findByProductIdAndActiveTrue(product.getId()).stream()
                .map(ProductVariant::getPrice)
                .min(Comparator.naturalOrder())
                .orElse(null);
        product.setMinPrice(min);
        productRepository.save(product);
    }
}
