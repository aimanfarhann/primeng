package com.sakai.backend.order;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.user.Role;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a month of DELIVERED demo purchases so the storefront's best-seller
 * ranking and its verified-purchaser review gate have real rows behind them.
 * Without this the homepage ranks a single product and every rating is zero.
 *
 * <p>Seeded orders carry the {@value #ORDER_PREFIX} number prefix, so they are
 * distinguishable from orders placed through checkout and this runner is
 * idempotent. They are historical records only: stock is not decremented,
 * because the inventory ledger starts from the day the shop opened.
 *
 * <p>The Spring ordering annotation is fully qualified because this package owns
 * a {@link Order} entity of its own.
 */
@Component
@org.springframework.core.annotation.Order(40)
public class DemoOrderSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoOrderSeeder.class);
    private static final String ORDER_PREFIX = "SEED-";
    private static final BigDecimal SHIPPING_FLAT = new BigDecimal("10.00");
    private static final BigDecimal TAX_RATE = new BigDecimal("0.06");

    /**
     * Review authors need names a shopper would believe; the accounts seeded by
     * {@code DataInitializer} are named for their role ("Standard User"), which
     * reads as placeholder text next to a review.
     */
    private static final String[][] BUYERS = {
            {"Nurul Hakim", "nurul@sakai.dev"},
            {"Tan Wei Ling", "weiling@sakai.dev"},
            {"Arjun Menon", "arjun@sakai.dev"},
            {"Siti Rahman", "siti@sakai.dev"},
            {"Daniel Foo", "danielfoo@sakai.dev"},
            {"Priya Nair", "priya@sakai.dev"},
            {"Faiz Abdullah", "faiz@sakai.dev"},
            {"Chen Mei Yi", "meiyi@sakai.dev"}
    };

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public DemoOrderSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder,
                           ProductRepository productRepository, ProductVariantRepository variantRepository,
                           OrderRepository orderRepository, OrderItemRepository orderItemRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    /** A product slug and how many units of it a basket contained. */
    private record Line(String productSlug, int quantity) {
    }

    /** One delivered order: who placed it, how long ago, and what was on it. */
    private record Basket(String buyerEmail, int daysAgo, List<Line> lines) {
    }

    /** A basket line resolved against the live catalog. */
    private record PricedLine(ProductVariant variant, String productName, int quantity) {

        BigDecimal lineTotal() {
            return variant.getPrice().multiply(BigDecimal.valueOf(quantity));
        }
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (orderRepository.countByOrderNumberStartingWith(ORDER_PREFIX) > 0) {
            return;
        }

        seedBuyers();
        int placed = 0;
        for (Basket basket : baskets()) {
            if (place(basket, placed + 1)) {
                placed++;
            }
        }
        log.info("Seeded {} delivered demo orders", placed);
    }

    private void seedBuyers() {
        for (String[] buyer : BUYERS) {
            if (!userRepository.existsByEmail(buyer[1])) {
                userRepository.save(new User(buyer[0], buyer[1], passwordEncoder.encode("user123"), Role.CUSTOMER));
            }
        }
    }

    // ---- Placement ----

    private boolean place(Basket basket, int sequence) {
        Optional<User> buyer = userRepository.findByEmail(basket.buyerEmail());
        if (buyer.isEmpty()) {
            log.warn("Skipping demo order: no buyer {}", basket.buyerEmail());
            return false;
        }
        List<PricedLine> lines = priceLines(basket);
        if (lines.isEmpty()) {
            return false;
        }

        Order order = saveOrder(basket, sequence, buyer.get(), subtotalOf(lines));
        for (PricedLine line : lines) {
            orderItemRepository.save(new OrderItem(order.getId(), line.variant().getId(), line.variant().getSku(),
                    line.productName(), line.variant().getAttributes(), line.variant().getPrice(), line.quantity()));
        }
        return true;
    }

    private List<PricedLine> priceLines(Basket basket) {
        List<PricedLine> lines = new ArrayList<>();
        for (Line line : basket.lines()) {
            Optional<Product> product = productRepository.findBySlug(line.productSlug());
            if (product.isEmpty()) {
                log.warn("Skipping demo order line: no product {}", line.productSlug());
                continue;
            }
            List<ProductVariant> variants = variantRepository.findByProductIdOrderByCreatedAtAsc(product.get().getId());
            if (variants.isEmpty()) {
                log.warn("Skipping demo order line: no variants for {}", line.productSlug());
                continue;
            }
            lines.add(new PricedLine(variants.get(0), product.get().getName(), line.quantity()));
        }
        return lines;
    }

    private BigDecimal subtotalOf(List<PricedLine> lines) {
        return lines.stream().map(PricedLine::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Order saveOrder(Basket basket, int sequence, User buyer, BigDecimal subtotal) {
        Order order = new Order(ORDER_PREFIX + String.format("%04d", sequence), buyer.getId(), buyer.getEmail(),
                OrderStatus.DELIVERED);
        BigDecimal tax = subtotal.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        order.setSubtotal(subtotal);
        order.setDiscountTotal(BigDecimal.ZERO);
        order.setShippingTotal(SHIPPING_FLAT);
        order.setTaxTotal(tax);
        order.setGrandTotal(subtotal.add(SHIPPING_FLAT).add(tax));
        order.setPlacedAt(Instant.now().minus(Duration.ofDays(basket.daysAgo())));
        order.setShippingAddress(addressFor(buyer.getName()));
        order.setBillingAddress(addressFor(buyer.getName()));
        return orderRepository.save(order);
    }

    private AddressSnapshot addressFor(String recipient) {
        return new AddressSnapshot(recipient, "+60 12-000 0000", "12 Jalan Tun Razak", null,
                "Kuala Lumpur", "Wilayah Persekutuan", "50400", "MY");
    }

    // ---- The month of trade ----

    /**
     * A merchandising-plausible month: cheap repeat-purchase goods (tees, bottles,
     * mugs) outsell mid-priced hardware, which outsells the long tail. The unit
     * ranking this produces is what the homepage's best-seller row shows, and
     * every buyer/product pair here is one a seeded review can legitimately cite.
     */
    private List<Basket> baskets() {
        List<Basket> baskets = new ArrayList<>();
        baskets.add(basket("nurul@sakai.dev", 27, line("classic-cotton-tee", 3), line("hydroflow-bottle-750ml", 1)));
        baskets.add(basket("weiling@sakai.dev", 26, line("aurora-wireless-headphones", 1), line("flux-usb-c-charger-65w", 1)));
        baskets.add(basket("arjun@sakai.dev", 24, line("ceramic-mug-set-4", 2), line("cotton-throw-blanket", 1)));
        baskets.add(basket("siti@sakai.dev", 23, line("hydra-glow-serum", 2), line("silk-facial-roller", 1)));
        baskets.add(basket("danielfoo@sakai.dev", 21, line("court-sneakers", 1), line("classic-cotton-tee", 2)));
        baskets.add(basket("priya@sakai.dev", 20, line("hydroflow-bottle-750ml", 2), line("flexgrip-yoga-mat", 1)));
        baskets.add(basket("faiz@sakai.dev", 19, line("aurora-wireless-headphones", 1), line("vertex-mechanical-keyboard", 1)));
        baskets.add(basket("meiyi@sakai.dev", 17, line("ceramic-mug-set-4", 3), line("glow-table-lamp", 1)));
        baskets.add(basket("nurul@sakai.dev", 16, line("aurora-wireless-headphones", 2)));
        baskets.add(basket("weiling@sakai.dev", 15, line("classic-cotton-tee", 4), line("merino-wool-beanie", 1)));
        baskets.add(basket("arjun@sakai.dev", 13, line("hydroflow-bottle-750ml", 3), line("resistance-band-set", 1)));
        baskets.add(basket("siti@sakai.dev", 12, line("hydra-glow-serum", 2), line("sunshield-spf50-lotion", 1)));
        baskets.add(basket("danielfoo@sakai.dev", 11, line("flux-usb-c-charger-65w", 2), line("orbit-wireless-mouse", 1)));
        baskets.add(basket("priya@sakai.dev", 9, line("ceramic-mug-set-4", 2), line("cotton-throw-blanket", 2)));
        baskets.add(basket("faiz@sakai.dev", 8, line("court-sneakers", 2), line("urban-hoodie", 1)));
        baskets.add(basket("meiyi@sakai.dev", 6, line("classic-cotton-tee", 3), line("hydra-glow-serum", 1)));
        baskets.add(basket("nurul@sakai.dev", 5, line("court-sneakers", 2), line("everyday-backpack", 1)));
        baskets.add(basket("weiling@sakai.dev", 4, line("aurora-wireless-headphones", 2), line("echo-noise-cancelling-earbuds", 1)));
        baskets.add(basket("arjun@sakai.dev", 3, line("hydroflow-bottle-750ml", 2), line("trail-trekking-poles", 1)));
        baskets.add(basket("priya@sakai.dev", 2, line("cotton-throw-blanket", 1), line("aroma-diffuser-300ml", 1)));
        baskets.add(basket("danielfoo@sakai.dev", 1, line("flux-usb-c-charger-65w", 2), line("nimbus-bluetooth-speaker", 1)));
        return baskets;
    }

    private static Basket basket(String buyerEmail, int daysAgo, Line... lines) {
        return new Basket(buyerEmail, daysAgo, List.of(lines));
    }

    private static Line line(String productSlug, int quantity) {
        return new Line(productSlug, quantity);
    }
}
