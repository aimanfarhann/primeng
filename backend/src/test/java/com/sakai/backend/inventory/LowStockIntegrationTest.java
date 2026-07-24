package com.sakai.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 15: a variant at or below its low-stock threshold surfaces on the
 * low-stock report and is counted on the dashboard.
 */
@AutoConfigureMockMvc
class LowStockIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void aVariantBelowThresholdAppearsOnTheLowStockReport() throws Exception {
        String admin = token("admin@sakai.dev", "admin123");
        UUID scarce = seedVariant(2);   // available 2, default threshold 5 -> low
        UUID healthy = seedVariant(500); // well above threshold -> not low

        MvcResult result = mockMvc.perform(get("/api/admin/inventory/low-stock")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn();

        JsonNode rows = objectMapper.readTree(result.getResponse().getContentAsString());
        boolean scarceListed = false;
        for (JsonNode row : rows) {
            assertThat(row.get("variantId").asText()).isNotEqualTo(healthy.toString());
            if (row.get("variantId").asText().equals(scarce.toString())) {
                scarceListed = true;
                assertThat(row.get("available").asInt()).isEqualTo(2);
                assertThat(row.get("threshold").asInt()).isEqualTo(5);
            }
        }
        assertThat(scarceListed).as("scarce variant on low-stock report").isTrue();
    }

    @Test
    void dashboardCountsLowStockVariants() throws Exception {
        String admin = token("admin@sakai.dev", "admin123");
        long before = lowStockCount(admin);
        seedVariant(1);
        assertThat(lowStockCount(admin)).isEqualTo(before + 1);
    }

    private long lowStockCount(String admin) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/dashboard/metrics")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("lowStockVariants").asLong();
    }

    private UUID seedVariant(int onHand) {
        Product product = productRepository.save(
                new Product("Low " + UUID.randomUUID(), "low-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(),
                "LS-" + UUID.randomUUID(), Map.of(), new BigDecimal("25.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), onHand));
        return variant.getId();
    }

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }
}
