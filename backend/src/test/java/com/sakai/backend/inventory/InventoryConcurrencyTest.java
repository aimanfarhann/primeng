package com.sakai.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.common.exception.InsufficientStockException;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Spec 5.2: 20 threads racing to buy the last 5 units must produce exactly 5
 * successes and 15 out-of-stock failures, with zero negative stock.
 */
class InventoryConcurrencyTest extends AbstractIntegrationTest {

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

    @Test
    void twentyThreadsRacingForFiveUnitsYieldExactlyFiveSuccesses() throws Exception {
        UUID variantId = seedVariantWithStock(5);

        int threadCount = 20;
        UUID reference = UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger outOfStock = new AtomicInteger();
        Instant expiry = Instant.now().plusSeconds(600);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(pool.submit(() -> {
                startGate.await();
                try {
                    inventoryService.reserve(variantId, 1, "TEST", reference, expiry);
                    successes.incrementAndGet();
                } catch (InsufficientStockException e) {
                    outOfStock.incrementAndGet();
                }
                return null;
            }));
        }
        startGate.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(successes.get()).isEqualTo(5);
        assertThat(outOfStock.get()).isEqualTo(15);

        InventoryItem item = inventoryRepository.findByVariantId(variantId).orElseThrow();
        assertThat(item.getQuantityReserved()).isEqualTo(5);
        assertThat(item.getQuantityOnHand()).isEqualTo(5); // on-hand untouched by reservation
        assertThat(item.getAvailable()).isZero();          // never negative

        assertThat(reservationRepository.findByReferenceTypeAndReferenceIdAndStatus("TEST", reference, ReservationStatus.ACTIVE))
                .hasSize(5);
    }

    private UUID seedVariantWithStock(int units) {
        Product product = productRepository.save(new Product(
                "Concurrency " + UUID.randomUUID(), "conc-" + UUID.randomUUID(), null, null, "TestCo"));
        ProductVariant variant = variantRepository.save(new ProductVariant(
                product.getId(), "CONC-" + UUID.randomUUID(), Map.of("Color", "Red"),
                new BigDecimal("10.00"), null, 100));
        inventoryRepository.save(new InventoryItem(variant.getId(), units));
        return variant.getId();
    }
}
