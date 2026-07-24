package com.sakai.backend.collection;

import com.sakai.backend.collection.dto.CollectionDtos.CollectionResponse;
import com.sakai.backend.collection.dto.CollectionDtos.HomepageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Public server-driven storefront: homepage and collection pages. */
@RestController
public class StorefrontController {

    private final CollectionService collectionService;

    public StorefrontController(CollectionService collectionService) {
        this.collectionService = collectionService;
    }

    @GetMapping("/api/storefront/homepage")
    public HomepageResponse homepage() {
        return collectionService.homepage();
    }

    @GetMapping("/api/collections/{slug}")
    public CollectionResponse collection(@PathVariable String slug) {
        return collectionService.getActiveBySlug(slug);
    }
}
