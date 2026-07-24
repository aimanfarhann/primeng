package com.sakai.backend.cart;

import com.sakai.backend.cart.dto.CartDtos.CartItemResponse;
import com.sakai.backend.cart.dto.CartDtos.CartResponse;
import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductImage;
import com.sakai.backend.catalog.ProductImageRepository;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.common.exception.InsufficientStockException;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.inventory.InventoryItemRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cart operations for authenticated users and guests (by session token).
 * Quantities are clamped to available stock; on login a guest cart is merged
 * into the user's active cart.
 */
@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository imageRepository;
    private final InventoryItemRepository inventoryRepository;

    public CartService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                       ProductVariantRepository variantRepository, ProductRepository productRepository,
                       ProductImageRepository imageRepository, InventoryItemRepository inventoryRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.imageRepository = imageRepository;
        this.inventoryRepository = inventoryRepository;
    }

    @Transactional
    public Cart getOrCreateForUser(UUID userId) {
        return cartRepository.findFirstByUserIdAndStatus(userId, CartStatus.ACTIVE)
                .orElseGet(() -> cartRepository.save(Cart.forUser(userId)));
    }

    @Transactional
    public Cart getOrCreateForSession(String sessionToken) {
        return cartRepository.findFirstBySessionTokenAndStatus(sessionToken, CartStatus.ACTIVE)
                .orElseGet(() -> cartRepository.save(Cart.forSession(sessionToken)));
    }

    @Transactional
    public CartItem addItem(Cart cart, UUID variantId, int quantity) {
        ProductVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> new NotFoundException("Variant not found"));
        int available = availableFor(variantId);

        Optional<CartItem> existing = cartItemRepository.findByCartIdAndVariantId(cart.getId(), variantId);
        int desired = existing.map(CartItem::getQuantity).orElse(0) + quantity;
        int clamped = Math.min(desired, available);
        if (clamped <= 0) {
            throw new InsufficientStockException(variantId, quantity, available);
        }

        CartItem item = existing.orElseGet(() -> new CartItem(cart.getId(), variantId, 0, variant.getPrice()));
        item.setQuantity(clamped);
        item.setUnitPriceSnapshot(variant.getPrice());
        return cartItemRepository.save(item);
    }

    @Transactional
    public CartItem updateItem(Cart cart, UUID itemId, int quantity) {
        CartItem item = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> new NotFoundException("Cart item not found"));
        int available = availableFor(item.getVariantId());
        int clamped = Math.min(Math.max(quantity, 1), available);
        if (clamped <= 0) {
            throw new InsufficientStockException(item.getVariantId(), quantity, available);
        }
        item.setQuantity(clamped);
        return cartItemRepository.save(item);
    }

    @Transactional
    public void removeItem(Cart cart, UUID itemId) {
        CartItem item = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> new NotFoundException("Cart item not found"));
        cartItemRepository.delete(item);
    }

    /**
     * Merges a guest cart (by session token) into the user's active cart on login.
     * Matching variants have their quantities summed then clamped to available
     * stock; the guest cart is deleted afterwards.
     */
    @Transactional
    public void mergeGuestIntoUser(String sessionToken, UUID userId) {
        if (sessionToken == null || sessionToken.isBlank()) {
            return;
        }
        Optional<Cart> guestOpt = cartRepository.findFirstBySessionTokenAndStatus(sessionToken, CartStatus.ACTIVE);
        if (guestOpt.isEmpty()) {
            return;
        }
        Cart guest = guestOpt.get();
        Cart userCart = getOrCreateForUser(userId);
        if (guest.getId().equals(userCart.getId())) {
            return;
        }

        for (CartItem guestItem : cartItemRepository.findByCartIdOrderByAddedAtAsc(guest.getId())) {
            int available = availableFor(guestItem.getVariantId());
            Optional<CartItem> existing = cartItemRepository.findByCartIdAndVariantId(userCart.getId(), guestItem.getVariantId());
            if (existing.isPresent()) {
                CartItem userItem = existing.get();
                userItem.setQuantity(Math.min(userItem.getQuantity() + guestItem.getQuantity(), available));
                cartItemRepository.save(userItem);
            } else {
                int qty = Math.min(guestItem.getQuantity(), available);
                if (qty > 0) {
                    cartItemRepository.save(new CartItem(userCart.getId(), guestItem.getVariantId(), qty, guestItem.getUnitPriceSnapshot()));
                }
            }
        }

        cartItemRepository.deleteByCartId(guest.getId());
        cartRepository.delete(guest);
    }

    @Transactional(readOnly = true)
    public CartResponse toResponse(Cart cart) {
        List<CartItem> items = cartItemRepository.findByCartIdOrderByAddedAtAsc(cart.getId());
        List<CartItemResponse> itemResponses = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int itemCount = 0;

        for (CartItem item : items) {
            ProductVariant variant = variantRepository.findById(item.getVariantId()).orElse(null);
            String productName = null;
            String productSlug = null;
            String sku = null;
            String imageUrl = null;
            Map<String, String> attributes = Map.of();

            if (variant != null) {
                sku = variant.getSku();
                attributes = variant.getAttributes();
                Product product = productRepository.findById(variant.getProductId()).orElse(null);
                if (product != null) {
                    productName = product.getName();
                    productSlug = product.getSlug();
                    imageUrl = imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(product.getId()).stream()
                            .findFirst().map(ProductImage::getUrl).orElse(null);
                }
            }

            itemResponses.add(new CartItemResponse(item.getId(), item.getVariantId(), productName, productSlug, sku,
                    attributes, imageUrl, item.getUnitPriceSnapshot(), item.getQuantity(), item.lineTotal(),
                    availableFor(item.getVariantId())));
            subtotal = subtotal.add(item.lineTotal());
            itemCount += item.getQuantity();
        }

        return new CartResponse(cart.getId(), itemResponses, subtotal, itemCount);
    }

    private int availableFor(UUID variantId) {
        return inventoryRepository.findByVariantId(variantId)
                .map(item -> item.getAvailable())
                .orElse(0);
    }
}
