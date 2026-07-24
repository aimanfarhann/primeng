package com.sakai.backend.admin;

import com.sakai.backend.catalog.ProductService;
import com.sakai.backend.catalog.dto.ProductDtos.ImageRequest;
import com.sakai.backend.catalog.dto.ProductDtos.ProductDetail;
import com.sakai.backend.catalog.dto.ProductDtos.ProductRequest;
import com.sakai.backend.catalog.dto.ProductDtos.ProductSummary;
import com.sakai.backend.catalog.dto.VariantDtos.VariantRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin product, variant and image management.
 */
@RestController
@RequestMapping("/api/admin/products")
@PreAuthorize("hasRole('ADMIN')")
public class AdminProductController {

    private final ProductService productService;

    public AdminProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public Page<ProductSummary> list(Pageable pageable) {
        return productService.listAll(pageable);
    }

    @GetMapping("/{id}")
    public ProductDetail get(@PathVariable UUID id) {
        return productService.getDetail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetail create(@Valid @RequestBody ProductRequest request) {
        return productService.create(request);
    }

    @PatchMapping("/{id}")
    public ProductDetail update(@PathVariable UUID id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        productService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetail addVariant(@PathVariable UUID id, @Valid @RequestBody VariantRequest request) {
        return productService.addVariant(id, request);
    }

    @PatchMapping("/{id}/variants/{variantId}")
    public ProductDetail updateVariant(@PathVariable UUID id, @PathVariable UUID variantId,
                                       @Valid @RequestBody VariantRequest request) {
        return productService.updateVariant(id, variantId, request);
    }

    @DeleteMapping("/{id}/variants/{variantId}")
    public ProductDetail deleteVariant(@PathVariable UUID id, @PathVariable UUID variantId) {
        return productService.deleteVariant(id, variantId);
    }

    @PostMapping("/{id}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetail addImage(@PathVariable UUID id, @Valid @RequestBody ImageRequest request) {
        return productService.addImage(id, request.url(), request.altText(), request.variantId(), request.primary());
    }
}
