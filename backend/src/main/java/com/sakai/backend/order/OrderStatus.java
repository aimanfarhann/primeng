package com.sakai.backend.order;

public enum OrderStatus {
    CREATED,
    AWAITING_PAYMENT,
    PAID,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    REFUNDED,
    PAYMENT_FAILED
}
