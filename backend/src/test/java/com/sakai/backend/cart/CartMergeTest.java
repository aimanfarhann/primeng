package com.sakai.backend.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.inventory.InventoryItem;
import com.sakai.backend.inventory.InventoryItemRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import com.sakai.backend.user.Role;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Spec 5.4: on login, a guest cart merges into the user's active cart —
 * matching variants have quantities summed then clamped to available stock, and
 * the guest cart is deleted.
 */
class CartMergeTest extends AbstractIntegrationTest {

    @Autowired
    private CartService cartService;
    @Autowired
    private CartRepository cartRepository;
    @Autowired
    private CartItemRepository cartItemRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;
    @Autowired
    private UserRepository userRepository;

    private UUID seedVariant(int stock) {
        Product product = productRepository.save(new Product(
                "Merge " + UUID.randomUUID(), "merge-" + UUID.randomUUID(), null, null, "TestCo"));
        ProductVariant variant = variantRepository.save(new ProductVariant(
                product.getId(), "MERGE-" + UUID.randomUUID(), Map.of(), new BigDecimal("20.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), stock));
        return variant.getId();
    }

    private UUID seedUser() {
        User user = userRepository.save(new User("Merge User", "merge-" + UUID.randomUUID() + "@test.dev", "x", Role.CUSTOMER));
        return user.getId();
    }

    @Test
    void mergeSumsMatchingVariantQuantities() {
        UUID variantId = seedVariant(100);
        UUID userId = seedUser();
        String session = "guest-" + UUID.randomUUID();

        Cart guest = cartService.getOrCreateForSession(session);
        cartService.addItem(guest, variantId, 2);
        Cart userCart = cartService.getOrCreateForUser(userId);
        cartService.addItem(userCart, variantId, 3);

        cartService.mergeGuestIntoUser(session, userId);

        var mergedItems = cartItemRepository.findByCartIdOrderByAddedAtAsc(userCart.getId());
        assertThat(mergedItems).hasSize(1);
        assertThat(mergedItems.get(0).getQuantity()).isEqualTo(5); // 2 + 3
        assertThat(cartRepository.findFirstBySessionTokenAndStatus(session, CartStatus.ACTIVE)).isEmpty();
    }

    @Test
    void mergeClampsToAvailableStock() {
        UUID variantId = seedVariant(4); // only 4 available
        UUID userId = seedUser();
        String session = "guest-" + UUID.randomUUID();

        Cart guest = cartService.getOrCreateForSession(session);
        cartService.addItem(guest, variantId, 2);
        Cart userCart = cartService.getOrCreateForUser(userId);
        cartService.addItem(userCart, variantId, 3);

        cartService.mergeGuestIntoUser(session, userId);

        var mergedItems = cartItemRepository.findByCartIdOrderByAddedAtAsc(userCart.getId());
        assertThat(mergedItems).hasSize(1);
        assertThat(mergedItems.get(0).getQuantity()).isEqualTo(4); // clamped from 5 to available 4
    }
}
