package com.sakai.backend.wishlist;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WishlistRepository extends JpaRepository<WishlistItem, UUID> {

    List<WishlistItem> findByUserIdOrderByCreatedAtDesc(UUID userId);

    boolean existsByUserIdAndVariantId(UUID userId, UUID variantId);

    void deleteByUserIdAndVariantId(UUID userId, UUID variantId);
}
