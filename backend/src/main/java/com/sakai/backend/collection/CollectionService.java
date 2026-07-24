package com.sakai.backend.collection;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductService;
import com.sakai.backend.catalog.ProductStatus;
import com.sakai.backend.catalog.dto.ProductDtos.ProductSummary;
import com.sakai.backend.collection.dto.CollectionDtos.CollectionRequest;
import com.sakai.backend.collection.dto.CollectionDtos.CollectionResponse;
import com.sakai.backend.collection.dto.CollectionDtos.HomepageResponse;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.common.SlugUtil;
import com.sakai.backend.common.exception.NotFoundException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Merchandising collections and the server-driven homepage (hero, featured
 * collections, best sellers, new arrivals) — all from data, no hardcoded ids.
 */
@Service
public class CollectionService {

    private static final int HOMEPAGE_SIZE = 8;
    private static final int BEST_SELLER_DAYS = 30;

    private final CollectionRepository collectionRepository;
    private final CollectionProductRepository membershipRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;

    public CollectionService(CollectionRepository collectionRepository, CollectionProductRepository membershipRepository,
                             ProductRepository productRepository, ProductService productService) {
        this.collectionRepository = collectionRepository;
        this.membershipRepository = membershipRepository;
        this.productRepository = productRepository;
        this.productService = productService;
    }

    // ---- Admin ----

    @Transactional
    public CollectionResponse create(CollectionRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        if (collectionRepository.existsBySlug(slug)) {
            throw new ConflictException("A collection with this slug already exists");
        }
        Collection collection = collectionRepository.save(new Collection(request.name(), slug, request.description(),
                request.heroImage(), request.sortOrder(), request.active() == null || request.active()));
        setProducts(collection.getId(), request.productIds());
        return toResponse(collection);
    }

    @Transactional
    public CollectionResponse update(UUID id, CollectionRequest request) {
        Collection collection = require(id);
        collection.setName(request.name());
        collection.setDescription(request.description());
        collection.setHeroImage(request.heroImage());
        collection.setSortOrder(request.sortOrder());
        if (request.active() != null) {
            collection.setActive(request.active());
        }
        collectionRepository.save(collection);
        setProducts(id, request.productIds());
        return toResponse(collection);
    }

    @Transactional
    public void delete(UUID id) {
        membershipRepository.deleteByCollectionId(id);
        collectionRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<CollectionResponse> listAll() {
        return collectionRepository.findAllByOrderBySortOrderAscCreatedAtAsc().stream().map(this::toResponse).toList();
    }

    // ---- Public ----

    @Transactional(readOnly = true)
    public CollectionResponse getActiveBySlug(String slug) {
        Collection collection = collectionRepository.findBySlug(slug)
                .filter(Collection::isActive)
                .orElseThrow(() -> new NotFoundException("Collection not found"));
        return toResponse(collection);
    }

    @Transactional(readOnly = true)
    public HomepageResponse homepage() {
        List<Collection> active = collectionRepository.findByActiveTrueOrderBySortOrderAscCreatedAtAsc();
        List<CollectionResponse> collections = active.stream().map(this::toResponse).toList();
        CollectionResponse hero = collections.isEmpty() ? null : collections.get(0);

        List<ProductSummary> bestSellers = productService.summarize(
                productRepository.bestSellers(Instant.now().minus(Duration.ofDays(BEST_SELLER_DAYS)), HOMEPAGE_SIZE));
        List<ProductSummary> newArrivals = productService.summarize(
                productRepository.findByStatusOrderByCreatedAtDesc(ProductStatus.ACTIVE, PageRequest.of(0, HOMEPAGE_SIZE)));
        return new HomepageResponse(hero, collections, bestSellers, newArrivals);
    }

    // ---- Internals ----

    private void setProducts(UUID collectionId, List<UUID> productIds) {
        membershipRepository.deleteByCollectionId(collectionId);
        if (productIds == null) {
            return;
        }
        int position = 0;
        for (UUID productId : productIds) {
            membershipRepository.save(new CollectionProduct(collectionId, productId, position++));
        }
    }

    private CollectionResponse toResponse(Collection c) {
        List<Product> products = new ArrayList<>();
        for (CollectionProduct membership : membershipRepository.findByCollectionIdOrderByPositionAsc(c.getId())) {
            productRepository.findById(membership.getProductId())
                    .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                    .ifPresent(products::add);
        }
        return new CollectionResponse(c.getId(), c.getName(), c.getSlug(), c.getDescription(), c.getHeroImage(),
                c.getSortOrder(), c.isActive(), productService.summarize(products));
    }

    private Collection require(UUID id) {
        return collectionRepository.findById(id).orElseThrow(() -> new NotFoundException("Collection not found"));
    }

    private String resolveSlug(String requested, String name) {
        return (requested != null && !requested.isBlank()) ? SlugUtil.toSlug(requested) : SlugUtil.toSlug(name);
    }
}
