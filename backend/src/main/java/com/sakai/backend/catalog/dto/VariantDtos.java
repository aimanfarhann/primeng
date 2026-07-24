package com.sakai.backend.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public final class VariantDtos {

    private VariantDtos() {
    }

    public record VariantRequest(
            @NotBlank(message = "SKU is required") String sku,
            Map<String, String> attributes,
            @NotNull(message = "Price is required") @PositiveOrZero BigDecimal price,
            BigDecimal compareAtPrice,
            @PositiveOrZero int weightGrams,
            Boolean active) {
    }

    public record VariantResponse(
            UUID id,
            String sku,
            Map<String, String> attributes,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int weightGrams,
            boolean active,
            int available) {
    }
}
