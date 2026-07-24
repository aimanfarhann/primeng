package com.sakai.backend.order;

/** An order status transition not permitted by the state machine. Maps to HTTP 409. */
public class IllegalOrderTransitionException extends RuntimeException {

    public IllegalOrderTransitionException(OrderStatus from, OrderStatus to) {
        super("Cannot transition order from " + from + " to " + to);
    }
}
