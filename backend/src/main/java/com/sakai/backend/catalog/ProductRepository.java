package com.sakai.backend.catalog;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    Optional<Product> findBySlug(String slug);

    boolean existsBySlug(String slug);

    long countByStatus(ProductStatus status);

    /**
     * Public storefront browse: only ACTIVE products, optional text/category/price
     * filters. Sortable/paginated via {@link Pageable} on {@code name},
     * {@code minPrice} or {@code createdAt}.
     */
    @Query("""
            select p from Product p
            where p.status = com.sakai.backend.catalog.ProductStatus.ACTIVE
              and (lower(p.name) like lower(concat('%', :q, '%'))
                   or lower(coalesce(p.brand, '')) like lower(concat('%', :q, '%')))
              and (:categoryId is null or p.categoryId = :categoryId)
              and (:minPrice is null or p.minPrice >= :minPrice)
              and (:maxPrice is null or p.minPrice <= :maxPrice)
            """)
    Page<Product> browse(
            @Param("q") String q,
            @Param("categoryId") UUID categoryId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            Pageable pageable);
}
