package com.sakai.backend.returns;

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
import com.sakai.backend.inventory.StockMovementRepository;
import com.sakai.backend.inventory.StockMovementType;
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
 * Phase 14 RMA: eligibility, the return state machine (illegal → 409), per-line
 * restock of exactly the returned quantity, and double-refund blocked.
 */
@AutoConfigureMockMvc
class ReturnIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;
    @Autowired
    private StockMovementRepository movementRepository;
    @Value("${app.payment.mock.webhook-secret}")
    private String webhookSecret;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private UUID seedVariant(String price, int stock) {
        Product product = productRepository.save(
                new Product("RMA " + UUID.randomUUID(), "rma-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "RM-" + UUID.randomUUID(),
                Map.of(), new BigDecimal(price), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), stock));
        return variant.getId();
    }

    private void adminTransition(String admin, String orderNumber, String target) throws Exception {
        String body = "SHIPPED".equals(target)
                ? "{\"targetStatus\":\"SHIPPED\",\"carrier\":\"PosLaju\",\"trackingNumber\":\"T1\"}"
                : "{\"targetStatus\":\"" + target + "\"}";
        mockMvc.perform(post("/api/admin/orders/" + orderNumber + "/transition").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
    }

    private String placeAndPay(String customer, Map<UUID, Integer> variantQty) throws Exception {
        for (Map.Entry<UUID, Integer> e : variantQty.entrySet()) {
            mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + customer)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"variantId\":\"" + e.getKey() + "\",\"quantity\":" + e.getValue() + "}"))
                    .andExpect(status().isOk());
        }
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
        return orderNumber;
    }

    private void deliver(String admin, String orderNumber) throws Exception {
        adminTransition(admin, orderNumber, "PROCESSING");
        adminTransition(admin, orderNumber, "SHIPPED");
        adminTransition(admin, orderNumber, "DELIVERED");
    }

    private String orderItemId(String customer, String orderNumber, UUID variantId) throws Exception {
        MvcResult r = mockMvc.perform(get("/api/me/orders/" + orderNumber).header("Authorization", "Bearer " + customer))
                .andExpect(status().isOk()).andReturn();
        for (JsonNode item : objectMapper.readTree(r.getResponse().getContentAsString()).get("items")) {
            if (item.get("variantId").asText().equals(variantId.toString())) {
                return item.get("id").asText();
            }
        }
        throw new IllegalStateException("order item not found");
    }

    private int onHand(UUID variantId) {
        return inventoryRepository.findByVariantId(variantId).orElseThrow().getQuantityOnHand();
    }

    private long returnMovements(UUID variantId) {
        return movementRepository.findByVariantIdOrderByCreatedAtDesc(variantId).stream()
                .filter(m -> m.getType() == StockMovementType.RETURN).count();
    }

    @Test
    void fullRmaLoopRestocksReturnedQuantityAndBlocksDoubleRefund() throws Exception {
        String customer = token("user@sakai.dev", "user123");
        String admin = token("admin@sakai.dev", "admin123");
        UUID variantA = seedVariant("30.00", 10);
        UUID variantB = seedVariant("40.00", 10);

        String orderNumber = placeAndPay(customer, Map.of(variantA, 2, variantB, 1));
        deliver(admin, orderNumber);
        assertThat(onHand(variantA)).isEqualTo(8); // 10 - 2 deducted on payment

        String itemA = orderItemId(customer, orderNumber, variantA);
        MvcResult req = mockMvc.perform(post("/api/me/orders/" + orderNumber + "/returns")
                        .header("Authorization", "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"CHANGED_MIND\",\"items\":[{\"orderItemId\":\"" + itemA + "\",\"quantity\":1}]}"))
                .andExpect(status().isCreated()).andReturn();
        String returnId = objectMapper.readTree(req.getResponse().getContentAsString()).get("id").asText();

        admin(admin, returnId, "approve");
        admin(admin, returnId, "receive");
        MvcResult refunded = admin(admin, returnId, "refund");
        JsonNode detail = objectMapper.readTree(refunded.getResponse().getContentAsString());
        assertThat(detail.get("status").asText()).isEqualTo("REFUNDED");
        assertThat(detail.get("refundAmount").asDouble()).isGreaterThan(0.0);

        // Restock: exactly the returned quantity (1) of variant A came back.
        assertThat(onHand(variantA)).isEqualTo(9);
        assertThat(returnMovements(variantA)).isEqualTo(1);

        // Double refund is blocked (return already REFUNDED, not RECEIVED).
        mockMvc.perform(post("/api/admin/returns/" + returnId + "/refund").header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict());
        assertThat(onHand(variantA)).isEqualTo(9); // unchanged
    }

    @Test
    void nonDeliveredOrderCannotBeReturned() throws Exception {
        String customer = token("user@sakai.dev", "user123");
        UUID variant = seedVariant("20.00", 10);
        String orderNumber = placeAndPay(customer, Map.of(variant, 1)); // PAID, not delivered
        String itemId = orderItemId(customer, orderNumber, variant);

        mockMvc.perform(post("/api/me/orders/" + orderNumber + "/returns")
                        .header("Authorization", "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"CHANGED_MIND\",\"items\":[{\"orderItemId\":\"" + itemId + "\",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownReturnReasonIsRejectedWith400NotServerError() throws Exception {
        String customer = token("user@sakai.dev", "user123");
        String admin = token("admin@sakai.dev", "admin123");
        UUID variant = seedVariant("20.00", 10);
        String orderNumber = placeAndPay(customer, Map.of(variant, 1));
        deliver(admin, orderNumber);
        String itemId = orderItemId(customer, orderNumber, variant);

        // A reason outside the ReturnReason enum must be a clean 400, not an unhandled 500.
        mockMvc.perform(post("/api/me/orders/" + orderNumber + "/returns")
                        .header("Authorization", "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"DEFECTIVE\",\"items\":[{\"orderItemId\":\"" + itemId + "\",\"quantity\":1}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refundingABeforeReceivedIsIllegal() throws Exception {
        String customer = token("user@sakai.dev", "user123");
        String admin = token("admin@sakai.dev", "admin123");
        UUID variant = seedVariant("25.00", 10);
        String orderNumber = placeAndPay(customer, Map.of(variant, 1));
        deliver(admin, orderNumber);
        String itemId = orderItemId(customer, orderNumber, variant);

        MvcResult req = mockMvc.perform(post("/api/me/orders/" + orderNumber + "/returns")
                        .header("Authorization", "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"DAMAGED\",\"items\":[{\"orderItemId\":\"" + itemId + "\",\"quantity\":1}]}"))
                .andExpect(status().isCreated()).andReturn();
        String returnId = objectMapper.readTree(req.getResponse().getContentAsString()).get("id").asText();

        // REQUESTED → refund is not a legal transition.
        mockMvc.perform(post("/api/admin/returns/" + returnId + "/refund").header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict());
    }

    private MvcResult admin(String admin, String returnId, String action) throws Exception {
        return mockMvc.perform(post("/api/admin/returns/" + returnId + "/" + action)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn();
    }
}
