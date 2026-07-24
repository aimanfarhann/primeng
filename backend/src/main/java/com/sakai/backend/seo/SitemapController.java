package com.sakai.backend.seo;

import com.sakai.backend.catalog.Category;
import com.sakai.backend.catalog.CategoryRepository;
import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductStatus;
import com.sakai.backend.collection.Collection;
import com.sakai.backend.collection.CollectionRepository;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Crawlability endpoints served at the domain root: a {@code sitemap.xml} built
 * from ACTIVE products, active categories and active collections, and a
 * {@code robots.txt} that opens the storefront but closes {@code /admin} and
 * {@code /api}. URLs point at the storefront (frontend base URL), not the API.
 */
@RestController
public class SitemapController {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final CollectionRepository collectionRepository;
    private final String base;

    public SitemapController(ProductRepository productRepository, CategoryRepository categoryRepository,
                             CollectionRepository collectionRepository,
                             @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.collectionRepository = collectionRepository;
        this.base = frontendBaseUrl.endsWith("/") ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                : frontendBaseUrl;
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    @Transactional(readOnly = true)
    public String sitemap() {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        url(xml, base + "/shop", null);
        for (Product product : productRepository.findByStatusOrderByCreatedAtDesc(ProductStatus.ACTIVE, Pageable.unpaged())) {
            url(xml, base + "/shop/" + product.getSlug(),
                    product.getUpdatedAt() == null ? null : DATE.format(product.getUpdatedAt()));
        }
        for (Category category : categoryRepository.findByActiveTrueOrderBySortOrderAscNameAsc()) {
            url(xml, base + "/shop/products?category=" + category.getSlug(), null);
        }
        for (Collection collection : collectionRepository.findByActiveTrueOrderBySortOrderAscCreatedAtAsc()) {
            url(xml, base + "/shop/products?collection=" + collection.getSlug(), null);
        }
        xml.append("</urlset>\n");
        return xml.toString();
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public String robots() {
        return "User-agent: *\n"
                + "Allow: /\n"
                + "Disallow: /admin\n"
                + "Disallow: /api\n"
                + "Sitemap: " + base + "/sitemap.xml\n";
    }

    private void url(StringBuilder xml, String loc, String lastmod) {
        xml.append("  <url><loc>").append(escape(loc)).append("</loc>");
        if (lastmod != null) {
            xml.append("<lastmod>").append(lastmod).append("</lastmod>");
        }
        xml.append("</url>\n");
    }

    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
