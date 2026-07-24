package com.sakai.backend.collection.dto;

import com.sakai.backend.catalog.dto.ProductDtos.ProductSummary;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;

public final class CollectionDtos {

    private CollectionDtos() {
    }

    public record CollectionRequest(
            @NotBlank String name,
            String slug,
            String description,
            String heroImage,
            int sortOrder,
            Boolean active,
            List<UUID> productIds) {
    }

    public record CollectionResponse(
            UUID id,
            String name,
            String slug,
            String description,
            String heroImage,
            int sortOrder,
            boolean active,
            List<ProductSummary> products) {
    }

    public record HomepageResponse(
            CollectionResponse hero,
            List<CollectionResponse> collections,
            List<ProductSummary> bestSellers,
            List<ProductSummary> newArrivals) {
    }
}
