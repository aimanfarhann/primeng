package com.sakai.backend.checkout;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Phase 10: guest order lookup returns the order only when order number AND email
 * both match; any mismatch is 404 (never reveals which field was wrong).
 */
@AutoConfigureMockMvc
class GuestOrderLookupIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String placeGuestOrder(String email) throws Exception {
        Product product = productRepository.save(
                new Product("Lookup " + UUID.randomUUID(), "lookup-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "LK-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("30.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 10));

        String session = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/cart/items").header("X-Cart-Session", session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variant.getId() + "\",\"quantity\":1}"))
                .andExpect(status().isOk());
        MvcResult placed = mockMvc.perform(post("/api/orders").header("X-Cart-Session", session)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"G\",\"phone\":\"012\",\"line1\":\"1\","
                                + "\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},"
                                + "\"region\":\"WEST_MY\",\"customerEmail\":\"" + email + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(placed.getResponse().getContentAsString()).get("orderNumber").asText();
    }

    private void lookup(String orderNumber, String email, int expect) throws Exception {
        mockMvc.perform(post("/api/orders/lookup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"" + orderNumber + "\",\"email\":\"" + email + "\"}"))
                .andExpect(status().is(expect));
    }

    @Test
    void matchingOrderNumberAndEmailReturnsOrder() throws Exception {
        String orderNumber = placeGuestOrder("guest@test.dev");
        MvcResult result = mockMvc.perform(post("/api/orders/lookup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"" + orderNumber + "\",\"email\":\"guest@test.dev\"}"))
                .andExpect(status().isOk()).andReturn();
        JsonNode order = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(order.get("orderNumber").asText()).isEqualTo(orderNumber);
    }

    @Test
    void wrongEmailIs404() throws Exception {
        String orderNumber = placeGuestOrder("guest@test.dev");
        lookup(orderNumber, "someone-else@test.dev", 404);
    }

    @Test
    void wrongOrderNumberIs404() throws Exception {
        placeGuestOrder("guest@test.dev");
        lookup("ORD-19700101-9999", "guest@test.dev", 404);
    }
}
