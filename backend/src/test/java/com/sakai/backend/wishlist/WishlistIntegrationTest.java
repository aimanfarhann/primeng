package com.sakai.backend.wishlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

/** Phase 12: per-user wishlist add → list → remove (server-side, survives sessions). */
@AutoConfigureMockMvc
class WishlistIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String register(String email) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Wish\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private UUID seedVariant() {
        Product product = productRepository.save(
                new Product("Wish " + UUID.randomUUID(), "wish-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "WI-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("40.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 5));
        return variant.getId();
    }

    private int wishlistSize(String token) throws Exception {
        MvcResult r = mockMvc.perform(get("/api/me/wishlist").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode arr = objectMapper.readTree(r.getResponse().getContentAsString());
        return arr.size();
    }

    @Test
    void addListRemove() throws Exception {
        String token = register("wish-" + UUID.randomUUID() + "@test.dev");
        UUID variantId = seedVariant();

        mockMvc.perform(post("/api/me/wishlist").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"variantId\":\"" + variantId + "\"}"))
                .andExpect(status().isCreated());
        assertThat(wishlistSize(token)).isEqualTo(1);

        // Adding the same variant again is idempotent (no duplicate).
        mockMvc.perform(post("/api/me/wishlist").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"variantId\":\"" + variantId + "\"}"))
                .andExpect(status().isCreated());
        assertThat(wishlistSize(token)).isEqualTo(1);

        mockMvc.perform(delete("/api/me/wishlist/" + variantId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        assertThat(wishlistSize(token)).isZero();
    }
}
