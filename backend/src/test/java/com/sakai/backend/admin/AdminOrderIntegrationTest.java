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
 * Phase 6 gate: an order moves through its lifecycle via the admin API; an
 * illegal transition returns 409; a refund updates payment and order together.
 */
@AutoConfigureMockMvc
class AdminOrderIntegrationTest extends AbstractIntegrationTest {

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

    /** Places an order as the customer and pays it (webhook) so it is PAID. */
    private String placeAndPay() throws Exception {
        String customer = token("user@sakai.dev", "user123");
        Product product = productRepository.save(new Product("Admin " + UUID.randomUUID(), "admin-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "AD-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("60.00"), null, 200));
        inventoryRepository.save(new InventoryItem(variant.getId(), 10));

        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variant.getId() + "\",\"quantity\":1}"))
                .andExpect(status().isOk());
        MvcResult placed = mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + customer)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"A\",\"phone\":\"012\",\"line1\":\"1\",\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},\"region\":\"WEST_MY\"}"))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString()).get("orderNumber").asText();

        String body = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"orderNumber\":\"" + orderNumber + "\",\"outcome\":\"SUCCESS\"}";
        mockMvc.perform(post("/api/webhooks/payment/mock").header("X-Signature", HmacSigner.hmacSha256Hex(body, webhookSecret))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        return orderNumber;
    }

    private JsonNode transition(String adminToken, String orderNumber, String target, int expect) throws Exception {
        // SHIPPED requires carrier + tracking (Phase 10 shipment tracking).
        String body = "SHIPPED".equals(target)
                ? "{\"targetStatus\":\"SHIPPED\",\"carrier\":\"PosLaju\",\"trackingNumber\":\"PL123456789MY\"}"
                : "{\"targetStatus\":\"" + target + "\"}";
        MvcResult r = mockMvc.perform(post("/api/admin/orders/" + orderNumber + "/transition")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is(expect)).andReturn();
        return expect < 300 ? objectMapper.readTree(r.getResponse().getContentAsString()) : null;
    }

    @Test
    void orderMovesThroughFullLifecycle() throws Exception {
        String orderNumber = placeAndPay();
        String admin = token("admin@sakai.dev", "admin123");

        assertThat(transition(admin, orderNumber, "PROCESSING", 200).get("status").asText()).isEqualTo("PROCESSING");
        assertThat(transition(admin, orderNumber, "SHIPPED", 200).get("status").asText()).isEqualTo("SHIPPED");
        JsonNode delivered = transition(admin, orderNumber, "DELIVERED", 200);
        assertThat(delivered.get("status").asText()).isEqualTo("DELIVERED");
        // History records each transition (created, awaiting, paid, processing, shipped, delivered).
        assertThat(delivered.get("history").size()).isGreaterThanOrEqualTo(6);
    }

    @Test
    void illegalTransitionReturns409() throws Exception {
        String orderNumber = placeAndPay();
        String admin = token("admin@sakai.dev", "admin123");
        // PAID cannot jump straight to DELIVERED.
        transition(admin, orderNumber, "DELIVERED", 409);
    }

    @Test
    void refundUpdatesPaymentAndOrderTogether() throws Exception {
        String orderNumber = placeAndPay();
        String admin = token("admin@sakai.dev", "admin123");

        MvcResult r = mockMvc.perform(post("/api/admin/orders/" + orderNumber + "/refund")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn();
        JsonNode detail = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(detail.get("status").asText()).isEqualTo("REFUNDED");
        assertThat(detail.get("paymentStatus").asText()).isEqualTo("REFUNDED");
    }

    @Test
    void adminOrderListIsForbiddenForCustomers() throws Exception {
        String customer = token("user@sakai.dev", "user123");
        mockMvc.perform(get("/api/admin/orders").header("Authorization", "Bearer " + customer))
                .andExpect(status().isForbidden());
    }
}
