package com.sakai.backend.notification;

import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderItem;
import com.sakai.backend.order.OrderItemRepository;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.order.OrderStatus;
import com.sakai.backend.order.OrderTransitionedEvent;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Turns order status transitions into queued transactional emails. Runs
 * synchronously inside the transition's transaction, so the outbox row commits
 * with the status change (it only enqueues — the actual send is the async drain,
 * so email transport can never roll back an order).
 */
@Component
public class OrderEmailListener {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final NotificationService notificationService;
    private final String storeName;
    private final String frontendBaseUrl;

    public OrderEmailListener(OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                              NotificationService notificationService,
                              @Value("${app.notifications.store-name:Sakai Store}") String storeName,
                              @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.notificationService = notificationService;
        this.storeName = storeName;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @EventListener
    public void onTransition(OrderTransitionedEvent event) {
        String type = typeFor(event.to());
        if (type == null) {
            return; // no email for this status
        }
        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            return;
        }
        notificationService.enqueue(type, order.getCustomerEmail(), subjectFor(type, order),
                buildPayload(type, order));
    }

    private String typeFor(OrderStatus to) {
        return switch (to) {
            case AWAITING_PAYMENT -> "ORDER_PLACED";
            case PAID -> "PAYMENT_CONFIRMED";
            case SHIPPED -> "ORDER_SHIPPED";
            case DELIVERED -> "ORDER_DELIVERED";
            case REFUNDED -> "ORDER_REFUNDED";
            default -> null;
        };
    }

    private String subjectFor(String type, Order order) {
        String n = order.getOrderNumber();
        return switch (type) {
            case "ORDER_PLACED" -> "Order " + n + " received";
            case "PAYMENT_CONFIRMED" -> "Payment received for order " + n;
            case "ORDER_SHIPPED" -> "Your order " + n + " has shipped";
            case "ORDER_DELIVERED" -> "Your order " + n + " was delivered";
            case "ORDER_REFUNDED" -> "Refund processed for order " + n;
            default -> "Order " + n;
        };
    }

    private Map<String, Object> buildPayload(String type, Order order) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("storeName", storeName);
        p.put("orderNumber", order.getOrderNumber());
        p.put("customerEmail", order.getCustomerEmail());
        p.put("subtotal", money(order.getSubtotal()));
        p.put("discountTotal", order.getDiscountTotal().signum() > 0 ? money(order.getDiscountTotal()) : null);
        p.put("shippingTotal", money(order.getShippingTotal()));
        p.put("taxTotal", money(order.getTaxTotal()));
        p.put("grandTotal", money(order.getGrandTotal()));
        p.put("currency", order.getCurrency());

        List<Map<String, Object>> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(this::lineOf).toList();
        p.put("items", items);

        switch (type) {
            case "ORDER_PLACED" -> {
                p.put("heading", "Thanks for your order");
                p.put("intro", "We've received order " + order.getOrderNumber()
                        + " and will email you when payment is confirmed.");
                p.put("lookupLink", frontendBaseUrl + "/shop/track?order=" + order.getOrderNumber());
            }
            case "PAYMENT_CONFIRMED" -> {
                p.put("heading", "Payment confirmed");
                p.put("intro", "We've received your payment for order " + order.getOrderNumber() + ". It's now being prepared.");
            }
            case "ORDER_SHIPPED" -> {
                p.put("heading", "Your order is on its way");
                p.put("intro", "Order " + order.getOrderNumber() + " has shipped.");
                p.put("carrier", order.getCarrier());
                p.put("trackingNumber", order.getTrackingNumber());
            }
            case "ORDER_DELIVERED" -> {
                p.put("heading", "Delivered");
                p.put("intro", "Order " + order.getOrderNumber() + " has been delivered. We hope you love it.");
            }
            case "ORDER_REFUNDED" -> {
                p.put("heading", "Refund processed");
                p.put("intro", "We've refunded order " + order.getOrderNumber() + ".");
                p.put("refundAmount", money(order.getGrandTotal()));
            }
            default -> { /* no extra fields */ }
        }
        return p;
    }

    private Map<String, Object> lineOf(OrderItem item) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("name", item.getProductNameSnapshot());
        line.put("sku", item.getSkuSnapshot());
        line.put("quantity", item.getQuantity());
        line.put("lineTotal", money(item.getLineTotal()));
        return line;
    }

    private String money(BigDecimal amount) {
        return String.format("RM %,.2f", amount);
    }
}
