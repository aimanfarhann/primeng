package com.sakai.backend.catalog;

import com.sakai.backend.common.SlugUtil;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds 5 categories and 40 ACTIVE products (each with several variants and an
 * image) when the catalog is empty. Prices are in MYR.
 */
@Component
@Order(20)
public class CatalogSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogSeeder.class);

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;

    public CatalogSeeder(CategoryRepository categoryRepository, ProductRepository productRepository,
                         ProductVariantRepository variantRepository, ProductImageRepository imageRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
    }

    /** name, brand, category-key, base price (MYR), color options, size options (may be empty). */
    private record Seed(String name, String brand, String category, double basePrice,
                        String[] colors, String[] sizes) {
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (productRepository.count() > 0) {
            return;
        }

        Map<String, UUID> categories = seedCategories();
        int productCount = 0;
        int variantCount = 0;

        for (Seed seed : products()) {
            UUID categoryId = categories.get(seed.category());
            Product product = new Product(seed.name(), SlugUtil.toSlug(seed.name()),
                    seed.name() + " — quality " + seed.category().toLowerCase() + " from " + seed.brand() + ".",
                    categoryId, seed.brand());
            product.activate();
            productRepository.save(product);

            BigDecimal min = null;
            int variantIndex = 0;
            String[] sizes = seed.sizes().length == 0 ? new String[] {""} : seed.sizes();
            for (String color : seed.colors()) {
                for (String size : sizes) {
                    Map<String, String> attrs = new LinkedHashMap<>();
                    attrs.put("Color", color);
                    if (!size.isEmpty()) {
                        attrs.put("Size", size);
                    }
                    BigDecimal price = BigDecimal.valueOf(seed.basePrice() + variantIndex * 5.0)
                            .setScale(2, java.math.RoundingMode.HALF_UP);
                    String sku = (SlugUtil.toSlug(seed.name()) + "-" + SlugUtil.toSlug(color)
                            + (size.isEmpty() ? "" : "-" + SlugUtil.toSlug(size))).toUpperCase();
                    ProductVariant variant = new ProductVariant(product.getId(), sku, attrs, price, null, 300 + variantIndex * 20);
                    variantRepository.save(variant);
                    min = (min == null || price.compareTo(min) < 0) ? price : min;
                    variantIndex++;
                    variantCount++;
                }
            }
            product.setMinPrice(min);
            productRepository.save(product);

            imageRepository.save(new ProductImage(product.getId(), null,
                    "https://picsum.photos/seed/" + product.getSlug() + "/600/600", seed.name(), 0, true));
            productCount++;
        }

        log.info("Seeded {} categories, {} products, {} variants", categories.size(), productCount, variantCount);
    }

    private Map<String, UUID> seedCategories() {
        Map<String, UUID> result = new LinkedHashMap<>();
        String[][] cats = {
                {"Electronics", "electronics"},
                {"Fashion", "fashion"},
                {"Home & Living", "home-living"},
                {"Sports & Outdoors", "sports"},
                {"Beauty", "beauty"}
        };
        int order = 0;
        for (String[] c : cats) {
            Category category = new Category(c[0], c[1], null, order++);
            categoryRepository.save(category);
            result.put(c[0], category.getId());
        }
        return result;
    }

    private List<Seed> products() {
        String[] apparelSizes = {"S", "M", "L", "XL"};
        String[] shoeSizes = {"7", "8", "9", "10", "11"};
        List<Seed> list = new ArrayList<>();

        // Electronics (8)
        list.add(new Seed("Aurora Wireless Headphones", "Soniq", "Electronics", 249.00, new String[] {"Black", "Silver", "Blue"}, new String[] {}));
        list.add(new Seed("Pulse Smartwatch 4", "Soniq", "Electronics", 599.00, new String[] {"Midnight", "Rose Gold"}, new String[] {}));
        list.add(new Seed("Nimbus Bluetooth Speaker", "BoomBox", "Electronics", 179.00, new String[] {"Charcoal", "Teal", "Red"}, new String[] {}));
        list.add(new Seed("Vertex Mechanical Keyboard", "KeyForge", "Electronics", 329.00, new String[] {"White", "Black"}, new String[] {}));
        list.add(new Seed("Flux USB-C Charger 65W", "VoltPro", "Electronics", 89.00, new String[] {"White", "Black"}, new String[] {}));
        list.add(new Seed("Lumen 4K Webcam", "ClearView", "Electronics", 219.00, new String[] {"Black"}, new String[] {}));
        list.add(new Seed("Echo Noise-Cancelling Earbuds", "Soniq", "Electronics", 399.00, new String[] {"Black", "Ivory"}, new String[] {}));
        list.add(new Seed("Orbit Wireless Mouse", "KeyForge", "Electronics", 119.00, new String[] {"Grey", "Pink", "Blue"}, new String[] {}));

        // Fashion (10)
        list.add(new Seed("Classic Cotton Tee", "Everline", "Fashion", 59.00, new String[] {"White", "Black", "Navy"}, apparelSizes));
        list.add(new Seed("Slim Fit Chinos", "Everline", "Fashion", 129.00, new String[] {"Khaki", "Navy"}, apparelSizes));
        list.add(new Seed("Breeze Linen Shirt", "Coastal", "Fashion", 149.00, new String[] {"White", "Sky"}, apparelSizes));
        list.add(new Seed("Trailblazer Runner", "Stride", "Fashion", 289.00, new String[] {"Black", "White", "Grey"}, shoeSizes));
        list.add(new Seed("Urban Hoodie", "Everline", "Fashion", 169.00, new String[] {"Grey", "Black"}, apparelSizes));
        list.add(new Seed("Denim Jacket", "Coastal", "Fashion", 239.00, new String[] {"Blue", "Black"}, apparelSizes));
        list.add(new Seed("Summit Windbreaker", "Stride", "Fashion", 199.00, new String[] {"Red", "Navy"}, apparelSizes));
        list.add(new Seed("Everyday Backpack", "Haul", "Fashion", 179.00, new String[] {"Black", "Olive"}, new String[] {}));
        list.add(new Seed("Merino Wool Beanie", "Coastal", "Fashion", 69.00, new String[] {"Charcoal", "Camel", "Burgundy"}, new String[] {}));
        list.add(new Seed("Court Sneakers", "Stride", "Fashion", 249.00, new String[] {"White", "Black"}, shoeSizes));

        // Home & Living (8)
        list.add(new Seed("Cloud Memory Pillow", "Nestly", "Home & Living", 99.00, new String[] {"White"}, new String[] {}));
        list.add(new Seed("Aroma Diffuser 300ml", "Calmly", "Home & Living", 129.00, new String[] {"Oak", "White"}, new String[] {}));
        list.add(new Seed("Ceramic Mug Set (4)", "Nestly", "Home & Living", 89.00, new String[] {"Terracotta", "Sage", "Slate"}, new String[] {}));
        list.add(new Seed("Linen Duvet Cover", "Nestly", "Home & Living", 259.00, new String[] {"Ivory", "Charcoal"}, new String[] {"Queen", "King"}));
        list.add(new Seed("Bamboo Cutting Board", "Rooted", "Home & Living", 79.00, new String[] {"Natural"}, new String[] {}));
        list.add(new Seed("Glow Table Lamp", "Lumino", "Home & Living", 149.00, new String[] {"Brass", "Matte Black"}, new String[] {}));
        list.add(new Seed("Cotton Throw Blanket", "Nestly", "Home & Living", 139.00, new String[] {"Mustard", "Grey", "Blush"}, new String[] {}));
        list.add(new Seed("Stackable Storage Bins (3)", "Rooted", "Home & Living", 109.00, new String[] {"Clear", "White"}, new String[] {}));

        // Sports & Outdoors (7)
        list.add(new Seed("FlexGrip Yoga Mat", "Zenith", "Sports & Outdoors", 119.00, new String[] {"Purple", "Teal", "Grey"}, new String[] {}));
        list.add(new Seed("HydroFlow Bottle 750ml", "Zenith", "Sports & Outdoors", 79.00, new String[] {"Steel", "Black", "Mint"}, new String[] {}));
        list.add(new Seed("Trail Trekking Poles", "Summit", "Sports & Outdoors", 189.00, new String[] {"Black"}, new String[] {}));
        list.add(new Seed("Adjustable Dumbbell 20kg", "IronCore", "Sports & Outdoors", 449.00, new String[] {"Black"}, new String[] {}));
        list.add(new Seed("Cycling Jersey", "Velocity", "Sports & Outdoors", 159.00, new String[] {"Red", "Blue"}, apparelSizes));
        list.add(new Seed("Resistance Band Set", "Zenith", "Sports & Outdoors", 69.00, new String[] {"Multi"}, new String[] {}));
        list.add(new Seed("Camp Dome Tent 2P", "Summit", "Sports & Outdoors", 349.00, new String[] {"Green", "Orange"}, new String[] {}));

        // Beauty (7)
        list.add(new Seed("Hydra Glow Serum", "Lumière", "Beauty", 129.00, new String[] {"30ml"}, new String[] {}));
        list.add(new Seed("Velvet Matte Lipstick", "Lumière", "Beauty", 69.00, new String[] {"Ruby", "Coral", "Nude", "Plum"}, new String[] {}));
        list.add(new Seed("Botanic Shampoo 500ml", "Verde", "Beauty", 49.00, new String[] {"Original", "Volumising"}, new String[] {}));
        list.add(new Seed("Silk Facial Roller", "Lumière", "Beauty", 89.00, new String[] {"Jade", "Quartz"}, new String[] {}));
        list.add(new Seed("Sunshield SPF50 Lotion", "Verde", "Beauty", 59.00, new String[] {"50ml"}, new String[] {}));
        list.add(new Seed("Nourish Hand Cream Trio", "Verde", "Beauty", 79.00, new String[] {"Assorted"}, new String[] {}));
        list.add(new Seed("Charcoal Detox Mask", "Lumière", "Beauty", 65.00, new String[] {"100ml"}, new String[] {}));

        return list;
    }
}
