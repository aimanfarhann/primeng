package com.sakai.backend.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.inventory.InventoryItem;
import com.sakai.backend.inventory.InventoryItemRepository;
import com.sakai.backend.payment.HmacSigner;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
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
 * Phase 11: only verified purchasers can review (403 otherwise), one review per
 * product (409), and product rating aggregates track approve → edit → re-approve
 * → delete exactly.
 */
@AutoConfigureMockMvc
class ReviewIntegrationTest extends AbstractIntegrationTest {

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

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private record Seeded(UUID productId, UUID variantId) {
    }

    private Seeded seedProduct() {
        Product product = productRepository.save(
                new Product("Review " + UUID.randomUUID(), "review-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "RV-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("50.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 10));
        return new Seeded(product.getId(), variant.getId());
    }

    private void adminTransition(String admin, String orderNumber, String target, String carrier, String tracking) throws Exception {
        String body = "SHIPPED".equals(target)
                ? "{\"targetStatus\":\"SHIPPED\",\"carrier\":\"" + carrier + "\",\"trackingNumber\":\"" + tracking + "\"}"
                : "{\"targetStatus\":\"" + target + "\"}";
        mockMvc.perform(post("/api/admin/orders/" + orderNumber + "/transition")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    /** Customer buys the variant and the admin walks the order to DELIVERED (a qualifying purchase). */
    private void buyAndDeliver(String customer, String admin, UUID variantId) throws Exception {
        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variantId + "\",\"quantity\":1}"))
                .andExpect(status().isOk());
        MvcResult placed = mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + customer)
                        .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"A\",\"phone\":\"012\",\"line1\":\"1\","
                                + "\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},"
                                + "\"region\":\"WEST_MY\"}"))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString()).get("orderNumber").asText();
        String wh = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"orderNumber\":\"" + orderNumber + "\",\"outcome\":\"SUCCESS\"}";
        mockMvc.perform(post("/api/webhooks/payment/mock").header("X-Signature", HmacSigner.hmacSha256Hex(wh, webhookSecret))
                        .contentType(MediaType.APPLICATION_JSON).content(wh)).andExpect(status().isOk());
        adminTransition(admin, orderNumber, "PROCESSING", null, null);
        adminTransition(admin, orderNumber, "SHIPPED", "PosLaju", "TRK123");
        adminTransition(admin, orderNumber, "DELIVERED", null, null);
    }

    private String createReview(String customer, UUID productId, int rating, int expect) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/products/" + productId + "/reviews")
                        .header("Authorization", "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":" + rating + ",\"title\":\"Good\",\"body\":\"Nice product\"}"))
                .andExpect(status().is(expect)).andReturn();
        return expect < 300 ? objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asText() : null;
    }

    private JsonNode summary(UUID productId) throws Exception {
        MvcResult r = mockMvc.perform(get("/api/products/" + productId + "/reviews/summary"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    @Test
    void nonPurchaserCannotReview() throws Exception {
        Seeded seeded = seedProduct();
        String stranger = token("user2@sakai.dev", "user123"); // never bought this product
        createReview(stranger, seeded.productId(), 5, 403);
    }

    @Test
    void duplicateReviewIsRejected() throws Exception {
        Seeded seeded = seedProduct();
        String admin = token("admin@sakai.dev", "admin123");
        String customer = token("user@sakai.dev", "user123");
        buyAndDeliver(customer, admin, seeded.variantId());

        createReview(customer, seeded.productId(), 4, 201);
        createReview(customer, seeded.productId(), 3, 409); // second review → conflict
    }

    @Test
    void aggregatesTrackApproveEditReapproveDelete() throws Exception {
        Seeded seeded = seedProduct();
        String admin = token("admin@sakai.dev", "admin123");
        String customer = token("user@sakai.dev", "user123");
        buyAndDeliver(customer, admin, seeded.variantId());

        String reviewId = createReview(customer, seeded.productId(), 4, 201);
        // PENDING → not counted yet.
        assertThat(summary(seeded.productId()).get("count").asInt()).isZero();

        // Approve → count 1, average 4.00.
        mockMvc.perform(post("/api/admin/reviews/" + reviewId + "/approve")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isNoContent());
        JsonNode afterApprove = summary(seeded.productId());
        assertThat(afterApprove.get("count").asInt()).isEqualTo(1);
        assertThat(afterApprove.get("average").asDouble()).isEqualTo(4.0);

        // Author edits → resets to PENDING → removed from aggregate.
        mockMvc.perform(patch("/api/reviews/" + reviewId).header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":2,\"title\":\"Meh\",\"body\":\"Changed my mind\"}"))
                .andExpect(status().isOk());
        assertThat(summary(seeded.productId()).get("count").asInt()).isZero();

        // Re-approve → count 1, average 2.00 (the edited rating).
        mockMvc.perform(post("/api/admin/reviews/" + reviewId + "/approve")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isNoContent());
        JsonNode afterReapprove = summary(seeded.productId());
        assertThat(afterReapprove.get("count").asInt()).isEqualTo(1);
        assertThat(afterReapprove.get("average").asDouble()).isEqualTo(2.0);

        // Delete → back to zero.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/reviews/" + reviewId).header("Authorization", "Bearer " + customer))
                .andExpect(status().isNoContent());
        assertThat(summary(seeded.productId()).get("count").asInt()).isZero();
    }
}
