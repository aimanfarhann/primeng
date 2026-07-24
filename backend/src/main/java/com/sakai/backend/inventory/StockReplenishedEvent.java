package com.sakai.backend.inventory;

import java.util.UUID;

/**
 * Published (in-transaction) when a variant's available quantity crosses from 0
 * to positive. Back-in-stock alerts subscribe to this rather than polling.
 */
public record StockReplenishedEvent(UUID variantId) {
}
