package com.sakai.backend.cart;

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
import com.sakai.backend.notification.NotificationOutboxRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import com.sakai.backend.user.UserRepository;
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
 * Phase 12: an idle cart owned by a known user gets exactly one reminder across
 * repeated job runs; a converted cart gets none. (Tests run with idle-hours=0 and
 * the scheduler disabled — see AbstractIntegrationTest.)
 */
@AutoConfigureMockMvc
class AbandonedCartJobTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AbandonedCartJob job;
    @Autowired
    private NotificationOutboxRepository outboxRepository;
    @Autowired
    private CartRepository cartRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String register(String email) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cart Tester\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private UUID seedVariant() {
        Product product = productRepository.save(
                new Product("Cart " + UUID.randomUUID(), "cart-" + UUID.randomUUID(), null, null, "T"));
        ProductVariant variant = variantRepository.save(new ProductVariant(product.getId(), "CA-" + UUID.randomUUID(),
                Map.of(), new BigDecimal("15.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 20));
        return variant.getId();
    }

    private void addToCart(String token, UUID variantId) throws Exception {
        mockMvc.perform(post("/api/cart/items").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":\"" + variantId + "\",\"quantity\":1}"))
                .andExpect(status().isOk());
    }

    @Test
    void idleCartGetsExactlyOneReminderAcrossRuns() throws Exception {
        String email = "abandon-" + UUID.randomUUID() + "@test.dev";
        addToCart(register(email), seedVariant());

        job.run();
        assertThat(outboxRepository.countByRecipientAndType(email, "ABANDONED_CART")).isEqualTo(1);

        job.run(); // second sweep must not send again (reminderSentAt is set)
        assertThat(outboxRepository.countByRecipientAndType(email, "ABANDONED_CART")).isEqualTo(1);
    }

    @Test
    void convertedCartIsNeverReminded() throws Exception {
        String email = "converted-" + UUID.randomUUID() + "@test.dev";
        addToCart(register(email), seedVariant());

        UUID userId = userRepository.findByEmail(email).orElseThrow().getId();
        Cart cart = cartRepository.findFirstByUserIdAndStatus(userId, CartStatus.ACTIVE).orElseThrow();
        cart.setStatus(CartStatus.CONVERTED);
        cartRepository.save(cart);

        job.run();
        assertThat(outboxRepository.countByRecipientAndType(email, "ABANDONED_CART")).isZero();
    }
}
