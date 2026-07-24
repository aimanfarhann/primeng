package com.sakai.backend.order;

import java.util.UUID;

/**
 * Published (synchronously, within the transition's transaction) whenever an
 * order changes status. Notification hooks subscribe to this rather than the
 * state machine calling email code directly.
 */
public record OrderTransitionedEvent(UUID orderId, OrderStatus from, OrderStatus to) {
}
