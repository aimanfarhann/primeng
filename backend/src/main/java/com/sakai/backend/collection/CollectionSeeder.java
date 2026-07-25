package com.sakai.backend.collection;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds three merchandising collections when none exist, so the storefront's
 * collection surfaces have real names, descriptions, hero images and membership
 * rather than an empty state.
 *
 * <p>Each collection cuts across the seeded categories the way a shop actually
 * merchandises — by the moment a customer is shopping for, not by the taxonomy
 * the catalog is filed under.
 */
@Component
@Order(60)
public class CollectionSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CollectionSeeder.class);

    private final CollectionRepository collectionRepository;
    private final CollectionProductRepository membershipRepository;
    private final ProductRepository productRepository;

    public CollectionSeeder(CollectionRepository collectionRepository,
                            CollectionProductRepository membershipRepository,
                            ProductRepository productRepository) {
        this.collectionRepository = collectionRepository;
        this.membershipRepository = membershipRepository;
        this.productRepository = productRepository;
    }

    /** A collection to seed, with its members named by product slug. */
    private record Seed(String name, String slug, String description, List<String> productSlugs) {
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (collectionRepository.count() > 0) {
            return;
        }

        int sortOrder = 0;
        for (Seed seed : seeds()) {
            Collection collection = collectionRepository.save(new Collection(seed.name(), seed.slug(),
                    seed.description(), heroImageFor(seed.slug()), sortOrder++, true));
            addMembers(collection, seed.productSlugs());
        }
        log.info("Seeded {} merchandising collections", sortOrder);
    }

    private void addMembers(Collection collection, List<String> productSlugs) {
        int position = 0;
        for (String slug : productSlugs) {
            Optional<Product> product = productRepository.findBySlug(slug);
            if (product.isEmpty()) {
                log.warn("Skipping collection member: no product {}", slug);
                continue;
            }
            membershipRepository.save(new CollectionProduct(collection.getId(), product.get().getId(), position++));
        }
    }

    /**
     * Placeholder photography from the same source the catalog uses, keyed by slug
     * so a collection's image is at least stable across restarts. Replacing these
     * with real art direction is a content job, not a code one.
     */
    private String heroImageFor(String slug) {
        return "https://picsum.photos/seed/collection-" + slug + "/1200/800";
    }

    private List<Seed> seeds() {
        return List.of(
                new Seed("The Desk", "the-desk",
                        "Everything that ends up within arm's reach of a keyboard. Chosen for the things "
                                + "you notice on the fortieth hour, not the first — key feel, cable length, "
                                + "how warm the charger gets.",
                        List.of("vertex-mechanical-keyboard", "orbit-wireless-mouse", "lumen-4k-webcam",
                                "flux-usb-c-charger-65w", "glow-table-lamp", "nimbus-bluetooth-speaker",
                                "aurora-wireless-headphones")),
                new Seed("Quiet Mornings", "quiet-mornings",
                        "The slow half hour before the day starts. Weighted mugs, a diffuser that runs "
                                + "without a hum, and the skincare that goes on before anything else.",
                        List.of("ceramic-mug-set-4", "aroma-diffuser-300ml", "cotton-throw-blanket",
                                "cloud-memory-pillow", "hydra-glow-serum", "silk-facial-roller",
                                "botanic-shampoo-500ml")),
                new Seed("Out of the House", "out-of-the-house",
                        "Packed for a weekend that might turn wet. Everything here has been picked for "
                                + "weight and for how small it goes when you need the bag for something else.",
                        List.of("camp-dome-tent-2p", "trail-trekking-poles", "summit-windbreaker",
                                "hydroflow-bottle-750ml", "everyday-backpack", "merino-wool-beanie",
                                "trailblazer-runner")));
    }
}
