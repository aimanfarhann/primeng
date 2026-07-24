package com.sakai.backend.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.UUID;

/**
 * Category request/response DTOs.
 */
public final class CategoryDtos {

    private CategoryDtos() {
    }

    public record CategoryRequest(
            @NotBlank(message = "Name is required") String name,
            String slug,
            UUID parentId,
            int sortOrder,
            Boolean active) {
    }

    public record CategoryResponse(
            UUID id,
            String name,
            String slug,
            UUID parentId,
            int sortOrder,
            boolean active) {
    }
}
