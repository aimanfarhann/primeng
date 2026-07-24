package com.sakai.backend.order;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single authority for order status changes (spec 5.3). Every successful
 * transition writes an {@link OrderStatusHistory} row; anything not permitted
 * throws {@link IllegalOrderTransitionException} (HTTP 409).
 *
 * <pre>
 * CREATED           -> AWAITING_PAYMENT, CANCELLED
 * AWAITING_PAYMENT  -> PAID, CANCELLED, PAYMENT_FAILED
 * PAID              -> PROCESSING, REFUNDED
 * PROCESSING        -> SHIPPED, REFUNDED
 * SHIPPED           -> DELIVERED
 * PAYMENT_FAILED    -> AWAITING_PAYMENT
 * </pre>
 */
@Service
public class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = buildTransitions();

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final ApplicationEventPublisher eventPublisher;

    public OrderStateMachine(OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository,
                             ApplicationEventPublisher eventPublisher) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.eventPublisher = eventPublisher;
    }

    public boolean canTransition(OrderStatus from, OrderStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public Set<OrderStatus> allowedFrom(OrderStatus from) {
        return ALLOWED.getOrDefault(from, Set.of());
    }

    @Transactional
    public Order transition(Order order, OrderStatus target, String changedBy, String reason) {
        OrderStatus from = order.getStatus();
        if (!canTransition(from, target)) {
            throw new IllegalOrderTransitionException(from, target);
        }
        order.applyStatus(target);
        orderRepository.save(order);
        historyRepository.save(new OrderStatusHistory(order.getId(), from, target, changedBy, reason));
        // Synchronous, in-transaction: notification hooks enqueue an outbox row that
        // commits with this transition (a dead email never rolls back the order).
        eventPublisher.publishEvent(new OrderTransitionedEvent(order.getId(), from, target));
        return order;
    }

    private static Map<OrderStatus, Set<OrderStatus>> buildTransitions() {
        Map<OrderStatus, Set<OrderStatus>> map = new EnumMap<>(OrderStatus.class);
        map.put(OrderStatus.CREATED, EnumSet.of(OrderStatus.AWAITING_PAYMENT, OrderStatus.CANCELLED));
        map.put(OrderStatus.AWAITING_PAYMENT, EnumSet.of(OrderStatus.PAID, OrderStatus.CANCELLED, OrderStatus.PAYMENT_FAILED));
        map.put(OrderStatus.PAID, EnumSet.of(OrderStatus.PROCESSING, OrderStatus.REFUNDED));
        map.put(OrderStatus.PROCESSING, EnumSet.of(OrderStatus.SHIPPED, OrderStatus.REFUNDED));
        map.put(OrderStatus.SHIPPED, EnumSet.of(OrderStatus.DELIVERED));
        map.put(OrderStatus.PAYMENT_FAILED, EnumSet.of(OrderStatus.AWAITING_PAYMENT));
        map.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
        map.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
        map.put(OrderStatus.REFUNDED, EnumSet.noneOf(OrderStatus.class));
        return map;
    }
}
