package com.sakai.backend.wishlist;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductImage;
import com.sakai.backend.catalog.ProductImageRepository;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.inventory.InventoryItemRepository;
import com.sakai.backend.wishlist.dto.WishlistItemResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A user's single wishlist. The list view resolves each variant's current price
 * and live stock so the storefront can show price/availability and "move to cart".
 */
@Service
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryRepository;
    private final ProductImageRepository imageRepository;

    public WishlistService(WishlistRepository wishlistRepository, ProductVariantRepository variantRepository,
                           ProductRepository productRepository, InventoryItemRepository inventoryRepository,
                           ProductImageRepository imageRepository) {
        this.wishlistRepository = wishlistRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.imageRepository = imageRepository;
    }

    @Transactional
    public void add(UUID userId, UUID variantId) {
        variantRepository.findById(variantId).orElseThrow(() -> new NotFoundException("Variant not found"));
        if (!wishlistRepository.existsByUserIdAndVariantId(userId, variantId)) {
            wishlistRepository.save(new WishlistItem(userId, variantId));
        }
    }

    @Transactional
    public void remove(UUID userId, UUID variantId) {
        wishlistRepository.deleteByUserIdAndVariantId(userId, variantId);
    }

    @Transactional(readOnly = true)
    public List<WishlistItemResponse> list(UUID userId) {
        return wishlistRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(item -> toResponse(item.getVariantId()))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private WishlistItemResponse toResponse(UUID variantId) {
        ProductVariant variant = variantRepository.findById(variantId).orElse(null);
        if (variant == null) {
            return null;
        }
        Product product = productRepository.findById(variant.getProductId()).orElse(null);
        int available = inventoryRepository.findByVariantId(variantId).map(i -> i.getAvailable()).orElse(0);
        String image = product == null ? null : imageRepository
                .findByProductIdOrderBySortOrderAscCreatedAtAsc(product.getId()).stream()
                .filter(ProductImage::isPrimary).findFirst()
                .or(() -> imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(product.getId()).stream().findFirst())
                .map(ProductImage::getUrl).orElse(null);
        return new WishlistItemResponse(
                variantId,
                product == null ? null : product.getSlug(),
                product == null ? "Product" : product.getName(),
                variant.getSku(),
                variant.getAttributes(),
                variant.getPrice(),
                available,
                image);
    }
}
