package com.sakai.backend.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
 * Phase 5 gate: place an order, pay via the mock webhook (order → PAID, stock
 * deducted once even on 5× replay), fail path leaves stock intact, idempotent
 * orders (5.5), price snapshots (5.1), and order ownership (5.9).
 */
@AutoConfigureMockMvc
class CheckoutIntegrationTest extends AbstractIntegrationTest {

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
        MvcResult result = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private ProductVariant seedVariant(int stock, String price) {
        Product product = productRepository.save(new Product(
                "Checkout " + UUID.randomUUID(), "checkout-" + UUID.randomUUID(), null, null, "TestCo"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(
                product.getId(), "CO-" + UUID.randomUUID(), Map.of("Color", "Blue"), new BigDecimal(price), null, 300));
        inventoryRepository.save(new InventoryItem(variant.getId(), stock));
        return variant;
    }

    private String addressJson() {
        return "\"shippingAddress\":{\"recipientName\":\"Ali\",\"phone\":\"0123456789\",\"line1\":\"1 Jalan Test\","
                + "\"city\":\"Kuala Lumpur\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"}";
    }

    private String placeOrder(String bearer, UUID variantId, int qty, String idemKey, String region) throws Exception {
        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variantId + "\",\"quantity\":" + qty + "}"))
                .andExpect(status().isOk());
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + bearer)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" + addressJson() + ",\"region\":\"" + region + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("orderNumber").asText();
    }

    private void postWebhook(String outcome, String eventId, String orderNumber, int expectStatus) throws Exception {
        String body = "{\"eventId\":\"" + eventId + "\",\"orderNumber\":\"" + orderNumber + "\",\"outcome\":\""
                + outcome + "\",\"method\":\"card\"}";
        String signature = HmacSigner.hmacSha256Hex(body, webhookSecret);
        mockMvc.perform(post("/api/webhooks/payment/mock").header("X-Signature", signature)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectStatus));
    }

    private String orderStatus(String orderNumber) throws Exception {
        MvcResult r = mockMvc.perform(get("/api/payments/" + orderNumber + "/status")).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("orderStatus").asText();
    }

    @Test
    void successWebhookReplayedFiveTimesPaysOnceAndDeductsStockOnce() throws Exception {
        String bearer = token("user@sakai.dev", "user123");
        ProductVariant variant = seedVariant(10, "100.00");
        String orderNumber = placeOrder(bearer, variant.getId(), 2, "idem-" + UUID.randomUUID(), "WEST_MY");

        // Reserved, not yet deducted.
        InventoryItem afterOrder = inventoryRepository.findByVariantId(variant.getId()).orElseThrow();
        assertThat(afterOrder.getQuantityReserved()).isEqualTo(2);
        assertThat(afterOrder.getQuantityOnHand()).isEqualTo(10);
        assertThat(orderStatus(orderNumber)).isEqualTo("AWAITING_PAYMENT");

        // Same webhook event 5 times.
        String eventId = "evt-" + UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            postWebhook("SUCCESS", eventId, orderNumber, 200);
        }

        assertThat(orderStatus(orderNumber)).isEqualTo("PAID");
        InventoryItem afterPaid = inventoryRepository.findByVariantId(variant.getId()).orElseThrow();
        assertThat(afterPaid.getQuantityOnHand()).isEqualTo(8);  // deducted exactly once
        assertThat(afterPaid.getQuantityReserved()).isZero();
    }

    @Test
    void failedPaymentLeavesStockIntact() throws Exception {
        String bearer = token("user@sakai.dev", "user123");
        ProductVariant variant = seedVariant(7, "50.00");
        String orderNumber = placeOrder(bearer, variant.getId(), 3, "idem-" + UUID.randomUUID(), "WEST_MY");

        postWebhook("FAIL", "evt-" + UUID.randomUUID(), orderNumber, 200);

        assertThat(orderStatus(orderNumber)).isEqualTo("PAYMENT_FAILED");
        InventoryItem item = inventoryRepository.findByVariantId(variant.getId()).orElseThrow();
        assertThat(item.getQuantityOnHand()).isEqualTo(7); // never deducted
    }

    @Test
    void badWebhookSignatureIsRejected() throws Exception {
        String bearer = token("user@sakai.dev", "user123");
        ProductVariant variant = seedVariant(5, "10.00");
        String orderNumber = placeOrder(bearer, variant.getId(), 1, "idem-" + UUID.randomUUID(), "WEST_MY");

        String body = "{\"eventId\":\"evt-x\",\"orderNumber\":\"" + orderNumber + "\",\"outcome\":\"SUCCESS\"}";
        mockMvc.perform(post("/api/webhooks/payment/mock").header("X-Signature", "deadbeef")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        assertThat(orderStatus(orderNumber)).isEqualTo("AWAITING_PAYMENT"); // unchanged
    }

    @Test
    void orderPlacementIsIdempotent() throws Exception {
        String bearer = token("user@sakai.dev", "user123");
        ProductVariant variant = seedVariant(10, "25.00");
        String key = "idem-" + UUID.randomUUID();
        String orderNumber = placeOrder(bearer, variant.getId(), 1, key, "WEST_MY");

        // Replay with the same key + same body returns the original order, 200, no new order.
        MvcResult replay = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + bearer)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" + addressJson() + ",\"region\":\"WEST_MY\"}"))
                .andExpect(status().isOk()).andReturn();
        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString()).get("orderNumber").asText())
                .isEqualTo(orderNumber);

        // Same key, different body -> 422.
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + bearer)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" + addressJson() + ",\"region\":\"EAST_MY\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void orderItemPriceIsSnapshotAndDoesNotChangeWithCatalog() throws Exception {
        String bearer = token("user@sakai.dev", "user123");
        ProductVariant variant = seedVariant(10, "40.00");
        String orderNumber = placeOrder(bearer, variant.getId(), 1, "idem-" + UUID.randomUUID(), "WEST_MY");

        // Change the live catalog price.
        variant.setPrice(new BigDecimal("999.99"));
        variantRepository.save(variant);

        MvcResult result = mockMvc.perform(get("/api/me/orders/" + orderNumber).header("Authorization", "Bearer " + bearer))
                .andExpect(status().isOk()).andReturn();
        JsonNode order = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(order.get("items").get(0).get("unitPrice").asDouble()).isEqualTo(40.00); // snapshot, not 999.99
        assertThat(order.get("subtotal").asDouble()).isEqualTo(40.00);
    }

    @Test
    void anotherUsersOrderReturns404NotLeakingExistence() throws Exception {
        String customerA = token("user@sakai.dev", "user123");
        ProductVariant variant = seedVariant(5, "10.00");
        String orderNumber = placeOrder(customerA, variant.getId(), 1, "idem-" + UUID.randomUUID(), "WEST_MY");

        // A second customer (customer B) must not see customer A's order — 404, not 403,
        // so the endpoint never reveals that the order exists.
        String customerB = token("user2@sakai.dev", "user123");
        mockMvc.perform(get("/api/me/orders/" + orderNumber).header("Authorization", "Bearer " + customerB))
                .andExpect(status().isNotFound());
    }
}
