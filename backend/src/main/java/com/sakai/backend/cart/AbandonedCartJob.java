package com.sakai.backend.cart;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.notification.NotificationService;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends one abandoned-cart reminder per cart per abandonment. Targets ACTIVE
 * carts owned by a known user (guests have no email), idle beyond the threshold,
 * not already reminded. Idempotent and concurrency-safe: {@code reminderSentAt}
 * is a compare-and-set (optimistic-lock version), so a second run — or a
 * concurrent one — never sends twice; a converted cart is excluded by status.
 */
@Component
public class AbandonedCartJob {

    private static final int BATCH = 100;

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final NotificationService notificationService;
    private final int idleHours;
    private final String storeName;
    private final String frontendBaseUrl;
    private final AbandonedCartJob self;

    public AbandonedCartJob(CartRepository cartRepository, CartItemRepository cartItemRepository,
                            UserRepository userRepository, ProductVariantRepository variantRepository,
                            ProductRepository productRepository, NotificationService notificationService,
                            @Value("${app.recovery.cart-idle-hours:24}") int idleHours,
                            @Value("${app.notifications.store-name:Sakai Store}") String storeName,
                            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl,
                            @Lazy AbandonedCartJob self) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.notificationService = notificationService;
        this.idleHours = idleHours;
        this.storeName = storeName;
        this.frontendBaseUrl = frontendBaseUrl;
        this.self = self;
    }

    @Scheduled(fixedDelayString = "${app.recovery.cart-reminder-interval-ms:300000}",
            initialDelayString = "${app.recovery.cart-reminder-initial-delay-ms:60000}")
    public void run() {
        Instant cutoff = Instant.now().minus(Duration.ofHours(idleHours));
        for (Cart cart : cartRepository.findAbandoned(cutoff, PageRequest.of(0, BATCH))) {
            try {
                self.remindOne(cart.getId());
            } catch (org.springframework.dao.OptimisticLockingFailureException lostRace) {
                // A concurrent run reminded this cart first — fine, only one email is sent.
            }
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void remindOne(UUID cartId) {
        Cart cart = cartRepository.findById(cartId).orElse(null);
        if (cart == null || cart.getStatus() != CartStatus.ACTIVE
                || cart.getUserId() == null || cart.getReminderSentAt() != null) {
            return;
        }
        User user = userRepository.findById(cart.getUserId()).orElse(null);
        if (user == null) {
            return;
        }
        List<CartItem> items = cartItemRepository.findByCartIdOrderByAddedAtAsc(cartId);
        if (items.isEmpty()) {
            return;
        }
        // Enqueue and CAS in one transaction: if the version check fails the outbox
        // row rolls back too, so a lost race never produces a duplicate email.
        notificationService.enqueue("ABANDONED_CART", user.getEmail(), "You left items in your cart",
                buildPayload(items));
        cart.setReminderSentAt(Instant.now());
        cartRepository.saveAndFlush(cart);
    }

    private Map<String, Object> buildPayload(List<CartItem> items) {
        List<Map<String, Object>> lines = items.stream().map(this::lineOf).toList();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("storeName", storeName);
        payload.put("heading", "Still thinking it over?");
        payload.put("intro", "You left these items in your cart — they're waiting for you.");
        payload.put("items", lines);
        payload.put("link", frontendBaseUrl + "/shop/cart");
        return payload;
    }

    private Map<String, Object> lineOf(CartItem item) {
        ProductVariant variant = variantRepository.findById(item.getVariantId()).orElse(null);
        String name = "Item";
        if (variant != null) {
            Product product = productRepository.findById(variant.getProductId()).orElse(null);
            name = product != null ? product.getName() : variant.getSku();
        }
        BigDecimal lineTotal = item.getUnitPriceSnapshot().multiply(BigDecimal.valueOf(item.getQuantity()));
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("name", name);
        line.put("quantity", item.getQuantity());
        line.put("lineTotal", String.format("RM %,.2f", lineTotal));
        return line;
    }
}
