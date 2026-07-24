package com.sakai.backend.seo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 16: the crawlability endpoints are public, an ACTIVE product appears in
 * the sitemap, and robots.txt closes the admin/API surface.
 */
@AutoConfigureMockMvc
class SitemapIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;

    @Test
    void sitemapIsPublicAndListsActiveProducts() throws Exception {
        String slug = "seo-" + UUID.randomUUID();
        Product product = productRepository.save(new Product("SEO " + slug, slug, null, null, "T"));
        product.activate();
        productRepository.save(product);

        MvcResult result = mockMvc.perform(get("/sitemap.xml"))
                .andExpect(status().isOk())
                .andReturn();
        String xml = result.getResponse().getContentAsString();
        assertThat(xml).contains("<urlset");
        assertThat(xml).contains("/shop/" + slug + "</loc>");
    }

    @Test
    void draftProductIsNotInTheSitemap() throws Exception {
        String slug = "draft-" + UUID.randomUUID();
        productRepository.save(new Product("Draft " + slug, slug, null, null, "T")); // stays DRAFT

        String xml = mockMvc.perform(get("/sitemap.xml")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(xml).doesNotContain("/shop/" + slug + "</loc>");
    }

    @Test
    void robotsTxtDisallowsAdminAndApi() throws Exception {
        String robots = mockMvc.perform(get("/robots.txt"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(robots).contains("Disallow: /admin");
        assertThat(robots).contains("Disallow: /api");
        assertThat(robots).contains("Sitemap:");
    }
}
