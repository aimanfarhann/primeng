package com.sakai.backend.catalog;

import com.sakai.backend.catalog.dto.ProductDtos.ProductDetail;
import com.sakai.backend.catalog.dto.ProductDtos.ProductRequest;
import com.sakai.backend.catalog.dto.ProductDtos.ProductSummary;
import com.sakai.backend.catalog.dto.VariantDtos.VariantRequest;
import com.sakai.backend.common.SlugUtil;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.common.exception.NotFoundException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final CategoryRepository categoryRepository;
    private final com.sakai.backend.inventory.InventoryItemRepository inventoryRepository;
    private final CatalogMapper mapper;

    public ProductService(
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            ProductImageRepository imageRepository,
            CategoryRepository categoryRepository,
            com.sakai.backend.inventory.InventoryItemRepository inventoryRepository,
            CatalogMapper mapper) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.categoryRepository = categoryRepository;
        this.inventoryRepository = inventoryRepository;
        this.mapper = mapper;
    }

    // ---- Public storefront ----

    @Transactional(readOnly = true)
    public Page<ProductSummary> browse(String q, String categorySlug, BigDecimal minPrice,
                                       BigDecimal maxPrice, Pageable pageable) {
        UUID categoryId = resolveCategoryId(categorySlug);
        if (categorySlug != null && !categorySlug.isBlank() && categoryId == null) {
            return Page.empty(pageable);
        }
        if (q != null && !q.isBlank()) {
            // Relevance-ranked full-text search; the native queries order by rank, so
            // pass a sort-free page. Fall back to trigram similarity on zero results.
            org.springframework.data.domain.Pageable byRelevance =
                    org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
            Page<Product> results = productRepository.searchFullText(q.trim(), categoryId, minPrice, maxPrice, byRelevance);
            if (results.isEmpty()) {
                results = productRepository.searchTrigram(q.trim(), categoryId, minPrice, maxPrice, byRelevance);
            }
            return results.map(this::toSummary);
        }
        // No search term: honour the requested sort (name/price/rating/createdAt).
        return productRepository.browse("", categoryId, minPrice, maxPrice, pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public List<String> autocomplete(String q) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        return productRepository.autocomplete(q.trim() + "%", q.trim());
    }

    /** "Did you mean" suggestion for a zero-result search, or null if none is close enough. */
    @Transactional(readOnly = true)
    public String suggestion(String q) {
        return (q == null || q.isBlank()) ? null : productRepository.suggestName(q.trim()).orElse(null);
    }

    /** Turns products into storefront summaries (with primary image + rating) — for collections/homepage. */
    @Transactional(readOnly = true)
    public List<ProductSummary> summarize(List<Product> products) {
        return products.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<ProductSummary> related(String slug) {
        Product product = productRepository.findBySlug(slug)
                .orElseThrow(() -> new NotFoundException("Product not found"));
        if (product.getCategoryId() == null) {
            return List.of();
        }
        return productRepository.relatedProducts(product.getCategoryId(), product.getId()).stream()
                .map(this::toSummary).toList();
    }

    /** Frequently bought together, falling back to related when there's no co-occurrence. */
    @Transactional(readOnly = true)
    public List<ProductSummary> boughtTogether(String slug) {
        Product product = productRepository.findBySlug(slug)
                .orElseThrow(() -> new NotFoundException("Product not found"));
        List<Product> together = productRepository.boughtTogether(product.getId());
        if (together.isEmpty()) {
            return related(slug);
        }
        return together.stream().map(this::toSummary).toList();
    }

    private UUID resolveCategoryId(String categorySlug) {
        if (categorySlug == null || categorySlug.isBlank()) {
            return null;
        }
        return categoryRepository.findBySlug(categorySlug).map(Category::getId).orElse(null);
    }

    private String categoryNameFor(UUID categoryId) {
        return categoryId == null ? null
                : categoryRepository.findById(categoryId).map(Category::getName).orElse(null);
    }

    @Transactional(readOnly = true)
    public ProductDetail getActiveBySlug(String slug) {
        Product product = productRepository.findBySlug(slug)
                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> new NotFoundException("Product not found"));
        return toDetail(product);
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public Page<ProductSummary> listAll(Pageable pageable) {
        return productRepository.findAll(pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public ProductDetail getDetail(UUID id) {
        return toDetail(requireProduct(id));
    }

    @Transactional
    public ProductDetail create(ProductRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        Product product = new Product(request.name(), slug, request.description(),
                request.categoryId(), request.brand());
        product.setCategoryName(categoryNameFor(request.categoryId()));
        applyStatus(product, request.status());
        return toDetail(productRepository.save(product));
    }

    @Transactional
    public ProductDetail update(UUID id, ProductRequest request) {
        Product product = requireProduct(id);
        product.setName(request.name());
        product.setDescription(request.description());
        product.setCategoryId(request.categoryId());
        product.setCategoryName(categoryNameFor(request.categoryId()));
        product.setBrand(request.brand());
        applyStatus(product, request.status());
        if (request.slug() != null && !request.slug().isBlank()) {
            String slug = SlugUtil.toSlug(request.slug());
            if (!slug.equals(product.getSlug()) && productRepository.existsBySlug(slug)) {
                throw new ConflictException("A product with this slug already exists");
            }
            product.setSlug(slug);
        }
        return toDetail(productRepository.save(product));
    }

    @Transactional
    public void delete(UUID id) {
        productRepository.delete(requireProduct(id));
    }

    // ---- Variants ----

    @Transactional
    public ProductDetail addVariant(UUID productId, VariantRequest request) {
        Product product = requireProduct(productId);
        if (variantRepository.existsBySku(request.sku())) {
            throw new ConflictException("A variant with this SKU already exists");
        }
        ProductVariant variant = new ProductVariant(product.getId(), request.sku(), request.attributes(),
                request.price(), request.compareAtPrice(), request.weightGrams());
        if (request.active() != null) {
            variant.setActive(request.active());
        }
        variantRepository.save(variant);
        recomputeMinPrice(product);
        return toDetail(product);
    }

    @Transactional
    public ProductDetail updateVariant(UUID productId, UUID variantId, VariantRequest request) {
        Product product = requireProduct(productId);
        ProductVariant variant = variantRepository.findByIdAndProductId(variantId, productId)
                .orElseThrow(() -> new NotFoundException("Variant not found"));
        if (!variant.getSku().equals(request.sku()) && variantRepository.existsBySku(request.sku())) {
            throw new ConflictException("A variant with this SKU already exists");
        }
        variant.setSku(request.sku());
        variant.setAttributes(request.attributes());
        variant.setPrice(request.price());
        variant.setCompareAtPrice(request.compareAtPrice());
        variant.setWeightGrams(request.weightGrams());
        if (request.active() != null) {
            variant.setActive(request.active());
        }
        variantRepository.save(variant);
        recomputeMinPrice(product);
        return toDetail(product);
    }

    @Transactional
    public ProductDetail deleteVariant(UUID productId, UUID variantId) {
        Product product = requireProduct(productId);
        ProductVariant variant = variantRepository.findByIdAndProductId(variantId, productId)
                .orElseThrow(() -> new NotFoundException("Variant not found"));
        variantRepository.delete(variant);
        recomputeMinPrice(product);
        return toDetail(product);
    }

    @Transactional
    public ProductDetail addImage(UUID productId, String url, String altText, UUID variantId, boolean primary) {
        Product product = requireProduct(productId);
        List<ProductImage> existing = imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(productId);
        ProductImage image = new ProductImage(productId, variantId, url, altText, existing.size(), primary);
        imageRepository.save(image);
        return toDetail(product);
    }

    // ---- Helpers ----

    private void recomputeMinPrice(Product product) {
        BigDecimal min = variantRepository.findByProductIdAndActiveTrue(product.getId()).stream()
                .map(ProductVariant::getPrice)
                .min(Comparator.naturalOrder())
                .orElse(null);
        product.setMinPrice(min);
        productRepository.save(product);
    }

    private void applyStatus(Product product, String status) {
        ProductStatus target = status == null || status.isBlank()
                ? ProductStatus.DRAFT
                : ProductStatus.valueOf(status.toUpperCase());
        if (target == ProductStatus.ACTIVE) {
            product.activate();
        } else {
            product.setStatus(target);
        }
    }

    private Product requireProduct(UUID id) {
        return productRepository.findById(id).orElseThrow(() -> new NotFoundException("Product not found"));
    }

    private String resolveSlug(String requestedSlug, String name) {
        String base = (requestedSlug != null && !requestedSlug.isBlank())
                ? SlugUtil.toSlug(requestedSlug)
                : SlugUtil.toSlug(name);
        String slug = base;
        int suffix = 2;
        while (productRepository.existsBySlug(slug)) {
            slug = base + "-" + suffix++;
        }
        return slug;
    }

    private ProductDetail toDetail(Product p) {
        var variants = variantRepository.findByProductIdOrderByCreatedAtAsc(p.getId()).stream()
                .map(v -> new com.sakai.backend.catalog.dto.VariantDtos.VariantResponse(
                        v.getId(), v.getSku(), v.getAttributes(), v.getPrice(), v.getCompareAtPrice(),
                        v.getWeightGrams(), v.isActive(),
                        inventoryRepository.findByVariantId(v.getId()).map(i -> i.getAvailable()).orElse(0)))
                .toList();
        var images = mapper.toImageResponses(imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(p.getId()));
        String categoryName = p.getCategoryId() == null ? null
                : categoryRepository.findById(p.getCategoryId()).map(Category::getName).orElse(null);
        return new ProductDetail(p.getId(), p.getName(), p.getSlug(), p.getDescription(), p.getCategoryId(),
                categoryName, p.getBrand(), p.getStatus().name(), p.getMinPrice(), p.getPublishedAt(),
                p.getRatingAverage(), p.getRatingCount(), variants, images);
    }

    private ProductSummary toSummary(Product p) {
        List<ProductImage> images = imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(p.getId());
        String primaryImage = images.stream().filter(ProductImage::isPrimary).findFirst()
                .or(() -> images.stream().findFirst())
                .map(ProductImage::getUrl)
                .orElse(null);
        return new ProductSummary(p.getId(), p.getName(), p.getSlug(), p.getBrand(),
                p.getMinPrice(), p.getStatus().name(), primaryImage, p.getRatingAverage(), p.getRatingCount());
    }
}
