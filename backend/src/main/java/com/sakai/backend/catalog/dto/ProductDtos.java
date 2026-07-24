package com.sakai.backend.catalog.dto;

import com.sakai.backend.catalog.dto.VariantDtos.VariantResponse;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductRequest(
            @NotBlank(message = "Name is required") String name,
            String slug,
            String description,
            UUID categoryId,
            String brand,
            String status) {
    }

    public record ImageResponse(
            UUID id,
            UUID variantId,
            String url,
            String altText,
            int sortOrder,
            boolean primary) {
    }

    public record ImageRequest(
            @jakarta.validation.constraints.NotBlank(message = "Image URL is required") String url,
            String altText,
            UUID variantId,
            boolean primary) {
    }

    /** Compact shape for listings. */
    public record ProductSummary(
            UUID id,
            String name,
            String slug,
            String brand,
            BigDecimal minPrice,
            String status,
            String primaryImageUrl,
            BigDecimal ratingAverage,
            int ratingCount) {
    }

    /** Full detail: product + variants + images. */
    public record ProductDetail(
            UUID id,
            String name,
            String slug,
            String description,
            UUID categoryId,
            String categoryName,
            String brand,
            String status,
            BigDecimal minPrice,
            Instant publishedAt,
            BigDecimal ratingAverage,
            int ratingCount,
            List<VariantResponse> variants,
            List<ImageResponse> images) {
    }
}
