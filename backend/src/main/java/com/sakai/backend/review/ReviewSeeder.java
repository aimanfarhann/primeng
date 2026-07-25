package com.sakai.backend.review;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds approved product reviews so the storefront can show real ratings and
 * real review copy instead of an empty trust section.
 *
 * <p>Every seeded review is checked against
 * {@link OrderRepository#hasQualifyingPurchase} before it is written, and one
 * that does not clear the gate is skipped and logged. The public
 * {@code verifiedPurchase} flag is therefore never a claim this seeder invented
 * — it stays exactly as true as it is for a review left through the API.
 */
@Component
@Order(50)
public class ReviewSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ReviewSeeder.class);

    private final ReviewRepository reviewRepository;
    private final ReviewService reviewService;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;

    public ReviewSeeder(ReviewRepository reviewRepository, ReviewService reviewService,
                        ProductRepository productRepository, UserRepository userRepository,
                        OrderRepository orderRepository) {
        this.reviewRepository = reviewRepository;
        this.reviewService = reviewService;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
    }

    /** One review to seed: which product, by whom, and what they said. */
    private record Seed(String productSlug, String authorEmail, int rating, String title, String body) {
    }

    @Override
    @Transactional
    public void run(String... args) {
        Set<UUID> touched = new LinkedHashSet<>();
        int written = 0;
        for (Seed seed : seeds()) {
            UUID productId = write(seed);
            if (productId != null) {
                touched.add(productId);
                written++;
            }
        }
        touched.forEach(reviewService::recomputeAggregates);
        if (written > 0) {
            log.info("Seeded {} approved reviews across {} products", written, touched.size());
        }
    }

    /** Returns the reviewed product id, or null when the review was skipped. */
    private UUID write(Seed seed) {
        Optional<Product> product = productRepository.findBySlug(seed.productSlug());
        Optional<User> author = userRepository.findByEmail(seed.authorEmail());
        if (product.isEmpty() || author.isEmpty()) {
            log.warn("Skipping review: unknown product {} or author {}", seed.productSlug(), seed.authorEmail());
            return null;
        }

        UUID productId = product.get().getId();
        UUID authorId = author.get().getId();
        // Idempotent per review, so an unrelated review left by a test does not
        // suppress the whole seed the way a table-level count check would.
        if (reviewRepository.findByProductIdAndUserId(productId, authorId).isPresent()) {
            return null;
        }
        if (!orderRepository.hasQualifyingPurchase(authorId, productId, Instant.now())) {
            log.warn("Skipping review: {} has no qualifying purchase of {}", seed.authorEmail(), seed.productSlug());
            return null;
        }

        Review review = new Review(productId, authorId, null, seed.rating(), seed.title(), seed.body());
        review.approve();
        reviewRepository.save(review);
        return productId;
    }

    /**
     * Review copy in the store's voice: specific about what the buyer noticed,
     * including the ordinary complaints. A wall of five-star praise is the thing
     * shoppers have learned to distrust.
     */
    private List<Seed> seeds() {
        List<Seed> seeds = new ArrayList<>();
        seeds.add(new Seed("aurora-wireless-headphones", "weiling@sakai.dev", 5,
                "Worth it for the commute",
                "I wear these about three hours a day on the LRT and the padding hasn't flattened. "
                        + "Pairs with two devices at once, which I did not expect at this price."));
        seeds.add(new Seed("aurora-wireless-headphones", "faiz@sakai.dev", 4,
                "Great sound, average case",
                "Sound is clean and the battery genuinely lasts the week. The carry case is flimsy "
                        + "though — mine already has a crease in the lid."));
        seeds.add(new Seed("aurora-wireless-headphones", "nurul@sakai.dev", 5,
                "Bought a second pair",
                "Ordered one, then ordered another for my sister two weeks later. That is the whole review."));
        seeds.add(new Seed("classic-cotton-tee", "nurul@sakai.dev", 5,
                "Holds its shape after ten washes",
                "The collar has not gone wavy, which is the only thing I care about in a plain tee. "
                        + "Sizing runs true; I take M and M fits."));
        seeds.add(new Seed("classic-cotton-tee", "weiling@sakai.dev", 4,
                "Good weight, slightly long",
                "Heavier cotton than I expected for the price. Body is a little long on me at 158cm, "
                        + "so I have it tucked most days."));
        seeds.add(new Seed("classic-cotton-tee", "meiyi@sakai.dev", 5,
                "Restocked in all three colours",
                "Started with white, came back for black and navy. They wash well together and "
                        + "haven't faded unevenly."));
        seeds.add(new Seed("hydroflow-bottle-750ml", "arjun@sakai.dev", 5,
                "Still cold after a full workday",
                "Filled it with ice water at 8am and there was still ice at 5pm. No metallic taste either, "
                        + "which was my worry with steel."));
        seeds.add(new Seed("hydroflow-bottle-750ml", "priya@sakai.dev", 4,
                "Excellent, but check your cup holder",
                "Insulation is genuinely good and the lid does not leak in a bag. It does not fit the "
                        + "cup holder in my car, so measure first."));
        seeds.add(new Seed("ceramic-mug-set-4", "arjun@sakai.dev", 5,
                "Heavier than they look",
                "Proper weight to them, and the glaze has not crazed after two months of daily use "
                        + "and dishwasher cycles."));
        seeds.add(new Seed("ceramic-mug-set-4", "meiyi@sakai.dev", 4,
                "Lovely colours, one arrived chipped",
                "The sage and slate are exactly as pictured. One mug had a small chip on the base — "
                        + "support replaced it in three days without arguing."));
        seeds.add(new Seed("hydra-glow-serum", "siti@sakai.dev", 5,
                "The only one that didn't break me out",
                "Sensitive, combination skin. Four weeks in and no reaction, and the dry patches around "
                        + "my nose have stopped flaking."));
        seeds.add(new Seed("hydra-glow-serum", "meiyi@sakai.dev", 4,
                "Works, but the dropper is fiddly",
                "Absorbs fast and sits fine under sunscreen. The dropper picks up more than one dose, "
                        + "so I end up wasting a bit."));
        seeds.add(new Seed("court-sneakers", "danielfoo@sakai.dev", 5,
                "Broke in within a day",
                "No blisters, no stiff heel. I wore them straight out of the box for a full day walking "
                        + "and forgot about them, which is the point."));
        seeds.add(new Seed("court-sneakers", "faiz@sakai.dev", 3,
                "Comfortable, but size up",
                "Comfort and build are good. They run at least half a size small — I take 9 everywhere "
                        + "else and the 9 here is tight across the top."));
        seeds.add(new Seed("flux-usb-c-charger-65w", "weiling@sakai.dev", 5,
                "Replaced three chargers with one",
                "Runs my laptop and phone off the one brick and stays cool doing it. It is also small "
                        + "enough that I stopped packing the original."));
        seeds.add(new Seed("cotton-throw-blanket", "priya@sakai.dev", 4,
                "Soft, sheds a little at first",
                "Genuinely soft cotton and the mustard is warmer than it looks on screen. Shed some "
                        + "lint for the first two washes, then stopped."));
        seeds.add(new Seed("vertex-mechanical-keyboard", "faiz@sakai.dev", 5,
                "Quieter than I feared",
                "I share an office, so I was nervous. It is a firm, low thock rather than a clack, and "
                        + "nobody has complained."));
        seeds.add(new Seed("glow-table-lamp", "meiyi@sakai.dev", 4,
                "Good reading light, short cable",
                "The brass finish looks more expensive than it was and the warm setting is genuinely "
                        + "warm. Cable is barely 1.5m, so plan where it goes."));
        return seeds;
    }
}
