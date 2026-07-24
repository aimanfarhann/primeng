package com.sakai.backend.admin;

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
import com.sakai.backend.inventory.InventoryItem;
import com.sakai.backend.inventory.InventoryItemRepository;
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
 * Phase 15: every admin mutation is recorded to the append-only audit log with
 * the acting admin, method, path and result.
 */
@AutoConfigureMockMvc
class AdminAuditIntegrationTest extends AbstractIntegrationTest {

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
    void anAdminMutationIsRecordedInTheAuditLog() throws Exception {
        String admin = token("admin@sakai.dev", "admin123");
        UUID variantId = seedVariant();

        mockMvc.perform(post("/api/admin/inventory/" + variantId + "/adjust")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"delta\":1,\"note\":\"stock count\"}"))
                .andExpect(status().isOk());

        MvcResult log = mockMvc.perform(get("/api/admin/audit-log")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn();

        JsonNode content = objectMapper.readTree(log.getResponse().getContentAsString()).get("content");
        boolean found = false;
        for (JsonNode entry : content) {
            if (entry.get("path").asText().contains(variantId.toString())
                    && "POST".equals(entry.get("action").asText())) {
                assertThat(entry.get("adminEmail").asText()).isEqualTo("admin@sakai.dev");
                assertThat(entry.get("statusCode").asInt()).isEqualTo(200);
                assertThat(entry.get("entityType").asText()).isEqualTo("inventory");
                found = true;
                break;
            }
        }
        assertThat(found).as("audit row for the inventory adjustment").isTrue();
    }

    @Test
    void readsAreNotAudited() throws Exception {
        String admin = token("admin@sakai.dev", "admin123");
        // A GET must not create an audit row; drive one and confirm the log has no GET rows.
        mockMvc.perform(get("/api/admin/dashboard/metrics").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());

        MvcResult log = mockMvc.perform(get("/api/admin/audit-log").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn();
        JsonNode content = objectMapper.readTree(log.getResponse().getContentAsString()).get("content");
        for (JsonNode entry : content) {
            assertThat(entry.get("action").asText()).isNotEqualTo("GET");
        }
    }

    private UUID seedVariant() {
        Product product = productRepository.save(
                new Product("Audit " + UUID.randomUUID(), "audit-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(),
                "AU-" + UUID.randomUUID(), Map.of(), new BigDecimal("30.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 10));
        return variant.getId();
    }

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }
}
