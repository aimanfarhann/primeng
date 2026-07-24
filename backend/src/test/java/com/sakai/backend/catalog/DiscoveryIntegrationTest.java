package com.sakai.backend.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.inventory.InventoryItem;
import com.sakai.backend.inventory.InventoryItemRepository;
import com.sakai.backend.payment.HmacSigner;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 13: full-text ranking (name outranks description), trigram typo fallback,
 * frequently-bought-together co-occurrence, and an admin collection surfacing on
 * the homepage without a code change.
 */
@AutoConfigureMockMvc
class DiscoveryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;
    @Value("${app.payment.mock.webhook-secret}")
    private String webhookSecret;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Product seedProduct(String name, String brand, String description) {
        Product product = new Product(name, "disc-" + UUID.randomUUID(), description, null, brand);
        product.activate();
        return productRepository.saveAndFlush(product);
    }

    private UUID seedVariant(UUID productId) {
        ProductVariant variant = variantRepository.save(new ProductVariant(productId, "DS-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("25.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 20));
        return variant.getId();
    }

    private JsonNode search(String q) throws Exception {
        MvcResult r = mockMvc.perform(get("/api/products").param("q", q).param("size", "20"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("content");
    }

    private String admin() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@sakai.dev\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private void placeAndPay(List<UUID> variantIds) throws Exception {
        String session = "disc-" + UUID.randomUUID();
        for (UUID variantId : variantIds) {
            mockMvc.perform(post("/api/cart/items").header("X-Cart-Session", session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"variantId\":\"" + variantId + "\",\"quantity\":1}"))
                    .andExpect(status().isOk());
        }
        MvcResult placed = mockMvc.perform(post("/api/orders").header("X-Cart-Session", session)
                        .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"D\",\"phone\":\"012\",\"line1\":\"1\","
                                + "\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},"
                                + "\"region\":\"WEST_MY\",\"customerEmail\":\"disc@test.dev\"}"))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString()).get("orderNumber").asText();
        String wh = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"orderNumber\":\"" + orderNumber + "\",\"outcome\":\"SUCCESS\"}";
        mockMvc.perform(post("/api/webhooks/payment/mock").header("X-Signature", HmacSigner.hmacSha256Hex(wh, webhookSecret))
                        .contentType(MediaType.APPLICATION_JSON).content(wh)).andExpect(status().isOk());
    }

    @Test
    void nameMatchOutranksDescriptionMatch() throws Exception {
        String token = "Qxzterm" + UUID.randomUUID().toString().substring(0, 6);
        Product named = seedProduct(token + " Blender", "Acme", "a kitchen appliance");
        seedProduct("Plain Toaster " + UUID.randomUUID(), "Acme", "a " + token + " compatible toaster");

        JsonNode results = search(token);
        assertThat(results.size()).isGreaterThanOrEqualTo(2);
        // The name-weighted (A) product ranks above the description-weighted (D) one.
        assertThat(results.get(0).get("slug").asText()).isEqualTo(named.getSlug());
    }

    @Test
    void misspelledBrandStillFoundViaTrigramFallback() throws Exception {
        Product product = seedProduct("Wireless Buds " + UUID.randomUUID(), "Nimbex", "great sound");

        // "Nimbe" is not a full-text lexeme of "Nimbex", so FTS is empty → trigram fallback on brand.
        JsonNode results = search("Nimbe");
        assertThat(results.size()).isGreaterThanOrEqualTo(1);
        boolean found = false;
        for (JsonNode p : results) {
            if (p.get("slug").asText().equals(product.getSlug())) {
                found = true;
            }
        }
        assertThat(found).isTrue();
    }

    @Test
    void frequentlyBoughtTogetherFromCoOccurrence() throws Exception {
        Product a = seedProduct("Alpha " + UUID.randomUUID(), "Acme", "x");
        Product b = seedProduct("Beta " + UUID.randomUUID(), "Acme", "y");
        UUID variantA = seedVariant(a.getId());
        UUID variantB = seedVariant(b.getId());

        // Two paid orders each containing A and B → co-occurrence count 2 (>= 2 threshold).
        placeAndPay(List.of(variantA, variantB));
        placeAndPay(List.of(variantA, variantB));

        MvcResult r = mockMvc.perform(get("/api/products/" + a.getSlug() + "/bought-together"))
                .andExpect(status().isOk()).andReturn();
        JsonNode together = objectMapper.readTree(r.getResponse().getContentAsString());
        boolean includesB = false;
        for (JsonNode p : together) {
            if (p.get("slug").asText().equals(b.getSlug())) {
                includesB = true;
            }
        }
        assertThat(includesB).isTrue();
    }

    @Test
    void adminCollectionAppearsOnHomepage() throws Exception {
        Product product = seedProduct("Featured " + UUID.randomUUID(), "Acme", "z");
        String name = "Summer Picks " + UUID.randomUUID().toString().substring(0, 6);

        mockMvc.perform(post("/api/admin/collections").header("Authorization", "Bearer " + admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"sortOrder\":0,\"active\":true,"
                                + "\"productIds\":[\"" + product.getId() + "\"]}"))
                .andExpect(status().isCreated());

        MvcResult r = mockMvc.perform(get("/api/storefront/homepage")).andExpect(status().isOk()).andReturn();
        JsonNode homepage = objectMapper.readTree(r.getResponse().getContentAsString());
        boolean found = false;
        for (JsonNode c : homepage.get("collections")) {
            if (c.get("name").asText().equals(name)) {
                found = true;
                assertThat(c.get("products").size()).isGreaterThanOrEqualTo(1);
            }
        }
        assertThat(found).isTrue();
    }
}
