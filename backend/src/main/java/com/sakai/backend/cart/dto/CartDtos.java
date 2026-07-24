package com.sakai.backend.cart.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CartDtos {

    private CartDtos() {
    }

    public record AddToCartRequest(
            @NotNull(message = "Variant is required") UUID variantId,
            @Min(value = 1, message = "Quantity must be at least 1") int quantity) {
    }

    public record UpdateQuantityRequest(
            @Min(value = 1, message = "Quantity must be at least 1") int quantity) {
    }

    public record CartItemResponse(
            UUID id,
            UUID variantId,
            String productName,
            String productSlug,
            String sku,
            Map<String, String> attributes,
            String imageUrl,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            int available) {
    }

    public record CartResponse(
            UUID id,
            List<CartItemResponse> items,
            BigDecimal subtotal,
            int itemCount) {
    }
}
