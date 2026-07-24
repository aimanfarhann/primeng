package com.sakai.backend.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    @Query("select coalesce(sum(o.grandTotal), 0) from Order o where o.status = :status")
    BigDecimal sumGrandTotalByStatus(@Param("status") OrderStatus status);

    /**
     * True when the user has a qualifying purchase of the product: a DELIVERED order,
     * or a PAID order placed before {@code paidCutoff}. Joins orders → items →
     * variants (entities reference by raw id, so this is a native query).
     */
    @Query(value = "select exists (select 1 from orders o "
            + "join order_items oi on oi.order_id = o.id "
            + "join product_variants pv on pv.id = oi.variant_id "
            + "where o.user_id = :userId and pv.product_id = :productId "
            + "and (o.status = 'DELIVERED' or (o.status = 'PAID' and o.placed_at < :paidCutoff)))",
            nativeQuery = true)
    boolean hasQualifyingPurchase(@Param("userId") UUID userId, @Param("productId") UUID productId,
                                  @Param("paidCutoff") Instant paidCutoff);

    Optional<Order> findByOrderNumber(String orderNumber);

    Optional<Order> findByOrderNumberAndUserId(String orderNumber, UUID userId);

    Page<Order> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Order> findByStatus(OrderStatus status, Pageable pageable);

    long countByOrderNumberStartingWith(String prefix);

    long countByStatus(OrderStatus status);
}
