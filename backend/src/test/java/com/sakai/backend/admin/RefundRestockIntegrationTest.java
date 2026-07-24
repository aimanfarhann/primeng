package com.sakai.backend.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * Phase 8: a refund optionally returns ordered quantities to stock. Restock is
 * per-refund (admin choice), happens once, writes RETURN movements, and only
 * when the order actually deducted (reached PAID).
 */
@AutoConfigureMockMvc
class RefundRestockIntegrationTest extends AbstractIntegrationTest {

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

    private record Placed(String orderNumber, UUID variantId) {
    }

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    /** Seeds a fresh single-variant product, then places an order for {@code qty}. Order is AWAITING_PAYMENT. */
    private Placed placeOrder(int stock, int qty) throws Exception {
        String customer = token("user@sakai.dev", "user123");
        Product product = productRepository.save(
                new Product("Refund " + UUID.randomUUID(), "refund-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "RF-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("60.00"), null, 200));
        inventoryRepository.save(new InventoryItem(variant.getId(), stock));

        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variant.getId() + "\",\"quantity\":" + qty + "}"))
                .andExpect(status().isOk());
        MvcResult placed = mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + customer)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"A\",\"phone\":\"012\",\"line1\":\"1\","
                                + "\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},"
                                + "\"region\":\"WEST_MY\"}"))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString()).get("orderNumber").asText();
        return new Placed(orderNumber, variant.getId());
    }

    private void pay(String orderNumber) throws Exception {
        String body = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"orderNumber\":\"" + orderNumber
                + "\",\"outcome\":\"SUCCESS\"}";
        mockMvc.perform(post("/api/webhooks/payment/mock")
                        .header("X-Signature", HmacSigner.hmacSha256Hex(body, webhookSecret))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    private void refund(String admin, String orderNumber, boolean restock, int expect) throws Exception {
        mockMvc.perform(post("/api/admin/orders/" + orderNumber + "/refund")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"restock\":" + restock + ",\"reason\":\"customer changed mind\"}"))
                .andExpect(status().is(expect));
    }

    private int onHand(UUID variantId) {
        return inventoryRepository.findByVariantId(variantId).orElseThrow().getQuantityOnHand();
    }

    private long returnMovements(UUID variantId) {
        return movementRepository.findByVariantIdOrderByCreatedAtDesc(variantId).stream()
                .filter(m -> m.getType() == StockMovementType.RETURN)
                .count();
    }

    @Test
    void refundWithRestockReturnsStockExactlyOnceAndWritesReturnMovement() throws Exception {
        Placed placed = placeOrder(10, 2);
        pay(placed.orderNumber());                       // reserve 2 -> deduct 2 -> on-hand 8
        assertThat(onHand(placed.variantId())).isEqualTo(8);
        String admin = token("admin@sakai.dev", "admin123");

        refund(admin, placed.orderNumber(), true, 200);

        assertThat(onHand(placed.variantId())).isEqualTo(10);          // 8 + 2 returned
        assertThat(returnMovements(placed.variantId())).isEqualTo(1);  // exactly one RETURN
    }

    @Test
    void refundWithoutRestockLeavesStockUntouched() throws Exception {
        Placed placed = placeOrder(10, 2);
        pay(placed.orderNumber());
        assertThat(onHand(placed.variantId())).isEqualTo(8);
        String admin = token("admin@sakai.dev", "admin123");

        refund(admin, placed.orderNumber(), false, 200);

        assertThat(onHand(placed.variantId())).isEqualTo(8);            // unchanged
        assertThat(returnMovements(placed.variantId())).isZero();       // no RETURN movement
    }

    @Test
    void replayingRefundDoesNotDoubleRestock() throws Exception {
        Placed placed = placeOrder(10, 2);
        pay(placed.orderNumber());
        String admin = token("admin@sakai.dev", "admin123");

        refund(admin, placed.orderNumber(), true, 200);
        assertThat(onHand(placed.variantId())).isEqualTo(10);

        // Replay: the payment is already REFUNDED, so the second call is rejected
        // and stock is never returned twice.
        refund(admin, placed.orderNumber(), true, 400);
        assertThat(onHand(placed.variantId())).isEqualTo(10);          // still 10, not 12
        assertThat(returnMovements(placed.variantId())).isEqualTo(1);  // still one RETURN
    }

    @Test
    void refundingAnOrderThatNeverDeductedDoesNotRestock() throws Exception {
        // Placed but NOT paid: stock was reserved, never deducted (never reached PAID).
        Placed placed = placeOrder(10, 2);
        assertThat(onHand(placed.variantId())).isEqualTo(10);
        String admin = token("admin@sakai.dev", "admin123");

        // Refund is rejected (only a PAID order can be refunded); restock=true must not apply.
        refund(admin, placed.orderNumber(), true, 400);

        assertThat(onHand(placed.variantId())).isEqualTo(10);          // unchanged
        assertThat(returnMovements(placed.variantId())).isZero();      // no RETURN movement
    }
}
