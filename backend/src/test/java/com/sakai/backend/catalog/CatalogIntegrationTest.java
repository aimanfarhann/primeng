package com.sakai.backend.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Phase 3 gate: an admin creates a product with 6 variants; it becomes visible
 * on the public storefront; filter, sort and pagination work.
 */
@AutoConfigureMockMvc
class CatalogIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String adminToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@sakai.dev\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void adminCreatesProductWithSixVariantsVisibleOnStorefront() throws Exception {
        String token = adminToken();
        String unique = UUID.randomUUID().toString().substring(0, 8);
        String name = "Test Gadget " + unique;

        // Create an ACTIVE product.
        MvcResult created = mockMvc.perform(post("/api/admin/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","description":"A test product","brand":"TestCo","status":"ACTIVE"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode product = objectMapper.readTree(created.getResponse().getContentAsString());
        String productId = product.get("id").asText();
        String slug = product.get("slug").asText();

        // Add 6 variants.
        String[] colors = {"Red", "Green", "Blue", "Black", "White", "Silver"};
        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/api/admin/products/" + productId + "/variants")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"sku":"TG-%s-%d","attributes":{"Color":"%s"},"price":%d.00,"weightGrams":200}
                                    """.formatted(unique, i, colors[i], 100 + i * 10)))
                    .andExpect(status().isCreated());
        }

        // Product detail (admin) shows 6 variants and a computed min price of 100.
        MvcResult detail = mockMvc.perform(get("/api/admin/products/" + productId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode detailBody = objectMapper.readTree(detail.getResponse().getContentAsString());
        assertThat(detailBody.get("variants")).hasSize(6);
        assertThat(detailBody.get("minPrice").asDouble()).isEqualTo(100.0);

        // Visible on the public storefront via search, with 6 variants on the detail page.
        MvcResult search = mockMvc.perform(get("/api/products").param("q", name))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = objectMapper.readTree(search.getResponse().getContentAsString());
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.get("content").get(0).get("name").asText()).isEqualTo(name);

        MvcResult publicDetail = mockMvc.perform(get("/api/products/" + slug))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(publicDetail.getResponse().getContentAsString()).get("variants")).hasSize(6);
    }

    @Test
    void storefrontFilterSortAndPaginationWork() throws Exception {
        // Seeded data: 40 products across 5 categories.
        MvcResult firstPage = mockMvc.perform(get("/api/products").param("size", "12"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = objectMapper.readTree(firstPage.getResponse().getContentAsString());
        assertThat(page.get("totalElements").asInt()).isGreaterThanOrEqualTo(40);
        assertThat(page.get("content")).hasSize(12);

        // Sort by price ascending: each product's price >= the previous one.
        MvcResult sorted = mockMvc.perform(get("/api/products").param("sort", "minPrice,asc").param("size", "40"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(sorted.getResponse().getContentAsString()).get("content");
        double previous = -1;
        for (JsonNode p : content) {
            if (!p.get("minPrice").isNull()) {
                double price = p.get("minPrice").asDouble();
                assertThat(price).isGreaterThanOrEqualTo(previous);
                previous = price;
            }
        }

        // Category filter narrows the result set.
        MvcResult fashion = mockMvc.perform(get("/api/products").param("categorySlug", "fashion"))
                .andExpect(status().isOk())
                .andReturn();
        int fashionTotal = objectMapper.readTree(fashion.getResponse().getContentAsString()).get("totalElements").asInt();
        assertThat(fashionTotal).isGreaterThan(0).isLessThan(40);
    }
}
