package com.sakai.backend.inventory;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically releases stock reservations that have passed their 15-minute
 * expiry, returning the held units to available stock.
 */
@Component
public class ReservationReleaseJob {

    private static final Logger log = LoggerFactory.getLogger(ReservationReleaseJob.class);

    private final InventoryService inventoryService;

    public ReservationReleaseJob(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @Scheduled(fixedDelayString = "${app.inventory.release-job-interval-ms:60000}")
    public void releaseExpiredReservations() {
        int released = inventoryService.releaseExpired(Instant.now());
        if (released > 0) {
            log.info("Released {} expired stock reservation(s)", released);
        }
    }
}
