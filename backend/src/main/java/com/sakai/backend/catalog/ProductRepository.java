package com.sakai.backend.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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

    // ---- Phase 13: discovery ----

    /** Weighted full-text search, ranked by relevance, with optional category/price filters. */
    @Query(value = """
            select * from products p
            where p.status = 'ACTIVE'
              and p.search_vector @@ websearch_to_tsquery('english', :q)
              and (cast(:categoryId as uuid) is null or p.category_id = cast(:categoryId as uuid))
              and (cast(:minPrice as numeric) is null or p.min_price >= cast(:minPrice as numeric))
              and (cast(:maxPrice as numeric) is null or p.min_price <= cast(:maxPrice as numeric))
            order by ts_rank(p.search_vector, websearch_to_tsquery('english', :q)) desc, p.created_at desc
            """,
            countQuery = """
            select count(*) from products p
            where p.status = 'ACTIVE' and p.search_vector @@ websearch_to_tsquery('english', :q)
              and (cast(:categoryId as uuid) is null or p.category_id = cast(:categoryId as uuid))
              and (cast(:minPrice as numeric) is null or p.min_price >= cast(:minPrice as numeric))
              and (cast(:maxPrice as numeric) is null or p.min_price <= cast(:maxPrice as numeric))
            """,
            nativeQuery = true)
    Page<Product> searchFullText(@Param("q") String q, @Param("categoryId") UUID categoryId,
                                 @Param("minPrice") BigDecimal minPrice, @Param("maxPrice") BigDecimal maxPrice,
                                 Pageable pageable);

    /** Trigram-similarity fallback when full-text finds nothing — typo tolerance over name and brand. */
    @Query(value = """
            select * from products p
            where p.status = 'ACTIVE'
              and (similarity(p.name, :q) > 0.2 or similarity(coalesce(p.brand, ''), :q) > 0.2)
              and (cast(:categoryId as uuid) is null or p.category_id = cast(:categoryId as uuid))
              and (cast(:minPrice as numeric) is null or p.min_price >= cast(:minPrice as numeric))
              and (cast(:maxPrice as numeric) is null or p.min_price <= cast(:maxPrice as numeric))
            order by greatest(similarity(p.name, :q), similarity(coalesce(p.brand, ''), :q)) desc, p.created_at desc
            """,
            countQuery = """
            select count(*) from products p
            where p.status = 'ACTIVE'
              and (similarity(p.name, :q) > 0.2 or similarity(coalesce(p.brand, ''), :q) > 0.2)
              and (cast(:categoryId as uuid) is null or p.category_id = cast(:categoryId as uuid))
              and (cast(:minPrice as numeric) is null or p.min_price >= cast(:minPrice as numeric))
              and (cast(:maxPrice as numeric) is null or p.min_price <= cast(:maxPrice as numeric))
            """,
            nativeQuery = true)
    Page<Product> searchTrigram(@Param("q") String q, @Param("categoryId") UUID categoryId,
                                @Param("minPrice") BigDecimal minPrice, @Param("maxPrice") BigDecimal maxPrice,
                                Pageable pageable);

    /** "Did you mean" — the closest product name by trigram similarity. */
    @Query(value = "select p.name from products p where p.status = 'ACTIVE' and similarity(p.name, :q) > 0.3 "
            + "order by similarity(p.name, :q) desc limit 1", nativeQuery = true)
    Optional<String> suggestName(@Param("q") String q);

    /** Autocomplete: top 8 name matches by prefix or trigram similarity. */
    @Query(value = "select p.name from products p where p.status = 'ACTIVE' "
            + "and (p.name ilike :prefix or similarity(p.name, :q) > 0.2) "
            + "order by (case when p.name ilike :prefix then 0 else 1 end), similarity(p.name, :q) desc, p.name asc limit 8",
            nativeQuery = true)
    List<String> autocomplete(@Param("prefix") String prefix, @Param("q") String q);

    /** Related: same category, in stock, excluding self, ranked by rating then recency. */
    @Query(value = """
            select p.* from products p
            where p.status = 'ACTIVE' and p.category_id = cast(:categoryId as uuid) and p.id <> cast(:productId as uuid)
              and exists (select 1 from product_variants v join inventory_items i on i.variant_id = v.id
                          where v.product_id = p.id and (i.quantity_on_hand - i.quantity_reserved) > 0)
            order by p.rating_average desc, p.created_at desc limit 8
            """, nativeQuery = true)
    List<Product> relatedProducts(@Param("categoryId") UUID categoryId, @Param("productId") UUID productId);

    /** Frequently bought together: products co-occurring in orders with this one (min 2), max 4. */
    @Query(value = """
            select p.* from products p
            join (
                select pv2.product_id as pid, count(distinct oi1.order_id) as cnt
                from order_items oi1
                join product_variants pv1 on pv1.id = oi1.variant_id
                join order_items oi2 on oi2.order_id = oi1.order_id
                join product_variants pv2 on pv2.id = oi2.variant_id
                where pv1.product_id = cast(:productId as uuid) and pv2.product_id <> cast(:productId as uuid)
                group by pv2.product_id
                having count(distinct oi1.order_id) >= 2
            ) co on co.pid = p.id
            where p.status = 'ACTIVE'
            order by co.cnt desc limit 4
            """, nativeQuery = true)
    List<Product> boughtTogether(@Param("productId") UUID productId);

    /** Best sellers: units sold in PAID+ orders since {@code since}. */
    @Query(value = """
            select p.* from products p
            join (
                select pv.product_id as pid, sum(oi.quantity) as units
                from order_items oi
                join product_variants pv on pv.id = oi.variant_id
                join orders o on o.id = oi.order_id
                where o.status in ('PAID', 'PROCESSING', 'SHIPPED', 'DELIVERED') and o.placed_at > :since
                group by pv.product_id
            ) bs on bs.pid = p.id
            where p.status = 'ACTIVE'
            order by bs.units desc limit :limit
            """, nativeQuery = true)
    List<Product> bestSellers(@Param("since") Instant since, @Param("limit") int limit);

    List<Product> findByStatusOrderByCreatedAtDesc(ProductStatus status, Pageable pageable);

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
