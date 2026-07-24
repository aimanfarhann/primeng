package com.sakai.backend.common.exception;

import java.util.UUID;

/** Not enough stock available to reserve. Maps to HTTP 409. */
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(UUID variantId, int requested, int available) {
        super("Insufficient stock for variant " + variantId + ": requested " + requested + ", available " + available);
    }
}
