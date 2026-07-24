package com.sakai.backend.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * Phase 15: invoice PDF. Admin can download any order's invoice; a customer can
 * download only their own (another customer's order is a 404, not a 403).
 */
@AutoConfigureMockMvc
class InvoiceIntegrationTest extends AbstractIntegrationTest {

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
    void adminDownloadsPdfOwnerDownloadsPdfAndAnotherCustomerGets404() throws Exception {
        String owner = token("user@sakai.dev", "user123");
        String orderNumber = placeOrder(owner);

        // Admin: any order.
        byte[] adminPdf = mockMvc.perform(get("/api/admin/orders/" + orderNumber + "/invoice.pdf")
                        .header("Authorization", "Bearer " + token("admin@sakai.dev", "admin123")))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentType())
                        .contains(MediaType.APPLICATION_PDF_VALUE))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(adminPdf, 0, 4)).isEqualTo("%PDF");

        // Owner: their own invoice.
        byte[] ownerPdf = mockMvc.perform(get("/api/me/orders/" + orderNumber + "/invoice.pdf")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(ownerPdf, 0, 4)).isEqualTo("%PDF");

        // A different customer: 404, never leaking existence.
        mockMvc.perform(get("/api/me/orders/" + orderNumber + "/invoice.pdf")
                        .header("Authorization", "Bearer " + token("user2@sakai.dev", "user123")))
                .andExpect(status().isNotFound());
    }

    private String placeOrder(String customer) throws Exception {
        Product product = productRepository.save(
                new Product("Inv " + UUID.randomUUID(), "inv-" + UUID.randomUUID(), null, null, "T"));
        product.activate();
        productRepository.save(product);
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(),
                "IV-" + UUID.randomUUID(), Map.of("size", "M"), new BigDecimal("75.00"), null, 150));
        inventoryRepository.save(new InventoryItem(variant.getId(), 20));

        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variant.getId() + "\",\"quantity\":2}"))
                .andExpect(status().isOk());
        MvcResult placed = mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + customer)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":{\"recipientName\":\"Aiman\",\"phone\":\"012\",\"line1\":\"1 Jln\","
                                + "\"city\":\"KL\",\"state\":\"WP\",\"postcode\":\"50000\",\"country\":\"Malaysia\"},"
                                + "\"region\":\"WEST_MY\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(placed.getResponse().getContentAsString()).get("orderNumber").asText();
    }

    private String token(String email, String password) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }
}
