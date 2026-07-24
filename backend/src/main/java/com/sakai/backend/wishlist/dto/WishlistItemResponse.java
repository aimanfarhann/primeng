package com.sakai.backend.wishlist.dto;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record WishlistItemResponse(
        UUID variantId,
        String productSlug,
        String productName,
        String sku,
        Map<String, String> attributes,
        BigDecimal price,
        int available,
        String primaryImageUrl) {
}
