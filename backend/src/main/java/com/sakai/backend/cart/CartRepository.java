package com.sakai.backend.cart;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartRepository extends JpaRepository<Cart, UUID> {

    Optional<Cart> findFirstByUserIdAndStatus(UUID userId, CartStatus status);

    Optional<Cart> findFirstBySessionTokenAndStatus(String sessionToken, CartStatus status);

    /** ACTIVE carts owned by a known user, idle since {@code cutoff}, not yet reminded. */
    @Query("select c from Cart c where c.status = com.sakai.backend.cart.CartStatus.ACTIVE "
            + "and c.userId is not null and c.reminderSentAt is null and c.updatedAt < :cutoff")
    List<Cart> findAbandoned(@Param("cutoff") Instant cutoff, Pageable pageable);
}
