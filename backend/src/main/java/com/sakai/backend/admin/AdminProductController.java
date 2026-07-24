package com.sakai.backend.admin;

import com.sakai.backend.catalog.ImageStorageService;
import com.sakai.backend.catalog.ProductService;
import com.sakai.backend.catalog.csv.ProductCsvDtos.ImportReport;
import com.sakai.backend.catalog.csv.ProductCsvService;
import com.sakai.backend.catalog.dto.ProductDtos.ImageRequest;
import com.sakai.backend.catalog.dto.ProductDtos.ProductDetail;
import com.sakai.backend.catalog.dto.ProductDtos.ProductRequest;
import com.sakai.backend.catalog.dto.ProductDtos.ProductSummary;
import com.sakai.backend.catalog.dto.VariantDtos.VariantRequest;
import com.sakai.backend.common.exception.BadRequestException;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin product, variant and image management.
 */
@RestController
@RequestMapping("/api/admin/products")
@PreAuthorize("hasRole('ADMIN')")
public class AdminProductController {

    private final ProductService productService;
    private final ImageStorageService imageStorageService;
    private final ProductCsvService productCsvService;

    public AdminProductController(ProductService productService, ImageStorageService imageStorageService,
                                  ProductCsvService productCsvService) {
        this.productService = productService;
        this.imageStorageService = imageStorageService;
        this.productCsvService = productCsvService;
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

    /**
     * Uploads an image file (validated by magic bytes, not the declared content type)
     * and attaches it to the product.
     */
    @PostMapping(value = "/{id}/images/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetail uploadImage(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "altText", required = false) String altText,
            @RequestParam(value = "variantId", required = false) UUID variantId,
            @RequestParam(value = "primary", defaultValue = "false") boolean primary) {
        String url = imageStorageService.store(file);
        return productService.addImage(id, url, altText, variantId, primary);
    }

    /**
     * Bulk product import. With {@code dryRun=true} (the default) every row is
     * validated and nothing is written; set {@code dryRun=false} to commit.
     */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport importCsv(@RequestParam("file") MultipartFile file,
                                  @RequestParam(value = "dryRun", defaultValue = "true") boolean dryRun) {
        if (file.isEmpty()) {
            throw new BadRequestException("No CSV file was uploaded");
        }
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8);
            return productCsvService.importCsv(content, dryRun);
        } catch (IOException e) {
            throw new BadRequestException("Could not read the uploaded file");
        }
    }

    @GetMapping(value = "/export.csv", produces = "text/csv")
    public ResponseEntity<String> exportCsv() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"products.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(productCsvService.exportCsv());
    }
}
