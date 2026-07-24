package com.sakai.backend.wishlist;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** One entry in a user's single wishlist. Unique per (user, variant). */
@Entity
@Table(name = "wishlist_items")
public class WishlistItem extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "variant_id", nullable = false)
    private UUID variantId;

    protected WishlistItem() {
    }

    public WishlistItem(UUID userId, UUID variantId) {
        this.userId = userId;
        this.variantId = variantId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getVariantId() {
        return variantId;
    }
}
