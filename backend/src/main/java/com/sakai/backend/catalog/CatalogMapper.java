package com.sakai.backend.catalog;

import com.sakai.backend.catalog.dto.CategoryDtos.CategoryResponse;
import com.sakai.backend.catalog.dto.ProductDtos.ImageResponse;
import com.sakai.backend.catalog.dto.VariantDtos.VariantResponse;
import java.util.List;
import org.mapstruct.Mapper;

/**
 * MapStruct entity → DTO mappings for the catalog. Composite responses
 * (product detail/summary) are assembled in the service using these parts.
 */
@Mapper(componentModel = "spring")
public interface CatalogMapper {

    CategoryResponse toResponse(Category category);

    List<CategoryResponse> toCategoryResponses(List<Category> categories);

    VariantResponse toResponse(ProductVariant variant);

    List<VariantResponse> toVariantResponses(List<ProductVariant> variants);

    ImageResponse toImageResponse(ProductImage image);

    List<ImageResponse> toImageResponses(List<ProductImage> images);
}
