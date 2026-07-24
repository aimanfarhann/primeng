package com.sakai.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Spec 5.2: reservations expire after their window; the release sweep returns
 * the held units to available stock and writes a RELEASE movement.
 */
class ReservationExpiryTest extends AbstractIntegrationTest {

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private InventoryItemRepository inventoryRepository;
    @Autowired
    private StockReservationRepository reservationRepository;
    @Autowired
    private StockMovementRepository movementRepository;

    @Test
    void expiredReservationsAreReleased() {
        Product product = productRepository.save(new Product(
                "Expiry " + UUID.randomUUID(), "expiry-" + UUID.randomUUID(), null, null, "TestCo"));
        ProductVariant variant = variantRepository.save(new ProductVariant(
                product.getId(), "EXP-" + UUID.randomUUID(), Map.of(), new BigDecimal("15.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), 10));

        UUID reference = UUID.randomUUID();
        // Reserve 3 units with an already-elapsed expiry.
        StockReservation reservation = inventoryService.reserve(
                variant.getId(), 3, "ORDER", reference, Instant.now().minusSeconds(1));

        assertThat(inventoryRepository.findByVariantId(variant.getId()).orElseThrow().getQuantityReserved()).isEqualTo(3);

        int released = inventoryService.releaseExpired(Instant.now());
        assertThat(released).isGreaterThanOrEqualTo(1);

        InventoryItem item = inventoryRepository.findByVariantId(variant.getId()).orElseThrow();
        assertThat(item.getQuantityReserved()).isZero();
        assertThat(item.getQuantityOnHand()).isEqualTo(10);
        assertThat(reservationRepository.findById(reservation.getId()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.RELEASED);
        assertThat(movementRepository.findByVariantIdOrderByCreatedAtDesc(variant.getId()))
                .anyMatch(m -> m.getType() == StockMovementType.RELEASE && m.getQuantityDelta() == 3);
    }
}
