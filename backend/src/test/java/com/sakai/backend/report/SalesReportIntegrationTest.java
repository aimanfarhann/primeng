package com.sakai.backend.report;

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
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.payment.HmacSigner;
import com.sakai.backend.report.SalesReportDtos.SalesReport;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
 * Phase 15: sales report. Net revenue is gross paid revenue minus refunds; a
 * fully refunded order nets to zero. Assertions are on before/after deltas
 * because the report aggregates the whole (shared) test database.
 */
@AutoConfigureMockMvc
class SalesReportIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private SalesReportService salesReportService;
    @Value("${app.payment.mock.webhook-secret}")
    private String webhookSecret;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void netRevenueIsGrossMinusRefundsAndAFullRefundNetsToZero() throws Exception {
        LocalDate from = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        LocalDate to = LocalDate.now(ZoneOffset.UTC).plusDays(1);
        SalesReport before = salesReportService.sales(from, to);

        UUID variant = seedVariant(new BigDecimal("40.00"), 50);
        String keptOrder = placeAndPay(variant, 2);
        String refundedOrder = placeAndPay(variant, 3);

        BigDecimal keptTotal = grandTotal(keptOrder);
        BigDecimal refundedTotal = grandTotal(refundedOrder);

        refundFully(refundedOrder);

        SalesReport after = salesReportService.sales(from, to);

        BigDecimal grossDelta = after.grossRevenue().subtract(before.grossRevenue());
        BigDecimal refundsDelta = after.refunds().subtract(before.refunds());
        BigDecimal netDelta = after.netRevenue().subtract(before.netRevenue());
        long ordersDelta = after.orders() - before.orders();
        long unitsDelta = after.units() - before.units();

        assertThat(grossDelta).isEqualByComparingTo(keptTotal.add(refundedTotal));
        assertThat(refundsDelta).isEqualByComparingTo(refundedTotal);
        assertThat(netDelta).isEqualByComparingTo(keptTotal); // refunded order contributes zero
        assertThat(ordersDelta).isEqualTo(2);
        assertThat(unitsDelta).isEqualTo(5); // 2 + 3
    }

    @Test
    void csvHasHeaderAndTotalRow() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String csv = salesReportService.toCsv(salesReportService.sales(today.minusDays(1), today.plusDays(1)));
        assertThat(csv).startsWith("date,gross_revenue,refunds,net_revenue,orders,units,aov");
        assertThat(csv).contains("\nTOTAL,");
    }

    // ---- helpers ----

    private UUID seedVariant(BigDecimal price, int stock) {
        Product product = productRepository.save(
                new Product("Report " + UUID.randomUUID(), "report-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(),
                "RP-" + UUID.randomUUID(), Map.of(), price, null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), stock));
        return variant.getId();
    }

    private String placeAndPay(UUID variantId, int qty) throws Exception {
        String customer = token("user@sakai.dev", "user123");
        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variantId + "\",\"quantity\":" + qty + "}"))
                .andExpect(status().isOk());
        MvcResult placed = mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + customer)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"A\",\"phone\":\"012\",\"line1\":\"1\","
                                + "\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},"
                                + "\"region\":\"WEST_MY\"}"))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString())
                .get("orderNumber").asText();
        String body = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"orderNumber\":\"" + orderNumber
                + "\",\"outcome\":\"SUCCESS\"}";
        mockMvc.perform(post("/api/webhooks/payment/mock")
                        .header("X-Signature", HmacSigner.hmacSha256Hex(body, webhookSecret))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        return orderNumber;
    }

    private void refundFully(String orderNumber) throws Exception {
        String admin = token("admin@sakai.dev", "admin123");
        mockMvc.perform(post("/api/admin/orders/" + orderNumber + "/refund")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"restock\":false,\"reason\":\"test\"}"))
                .andExpect(status().isOk());
    }

    private BigDecimal grandTotal(String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        return order.getGrandTotal();
    }

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }
}
