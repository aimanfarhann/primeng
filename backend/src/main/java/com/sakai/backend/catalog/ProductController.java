package com.sakai.backend.catalog;

import com.sakai.backend.catalog.dto.ProductDtos.ProductDetail;
import com.sakai.backend.catalog.dto.ProductDtos.ProductSummary;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public storefront catalog browsing. Server-side filtered, sorted and paginated.
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public Page<ProductSummary> browse(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            Pageable pageable) {
        return productService.browse(q, categorySlug, minPrice, maxPrice, pageable);
    }

    @GetMapping("/{slug}")
    public ProductDetail detail(@PathVariable String slug) {
        return productService.getActiveBySlug(slug);
    }
}
