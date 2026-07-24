package com.sakai.backend.payment;

import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.inventory.InventoryService;
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.order.OrderStateMachine;
import com.sakai.backend.order.OrderStatus;
import com.sakai.backend.payment.PaymentProvider.PaymentIntent;
import com.sakai.backend.payment.PaymentProvider.PaymentResult;
import java.math.BigDecimal;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payment orchestration. The webhook — not the browser redirect — is what moves
 * an order to PAID (spec 5.6). Webhooks are verified, persisted before
 * processing, and deduplicated by provider event id, so replays are no-ops.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String ORDER_REF = "ORDER";

    public enum WebhookOutcome {
        PROCESSED,
        DUPLICATE,
        INVALID_SIGNATURE
    }

    private final PaymentProvider provider;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookEventRepository webhookRepository;
    private final OrderRepository orderRepository;
    private final OrderStateMachine stateMachine;
    private final InventoryService inventoryService;

    public PaymentService(PaymentProvider provider, PaymentRepository paymentRepository,
                          PaymentWebhookEventRepository webhookRepository, OrderRepository orderRepository,
                          OrderStateMachine stateMachine, InventoryService inventoryService) {
        this.provider = provider;
        this.paymentRepository = paymentRepository;
        this.webhookRepository = webhookRepository;
        this.orderRepository = orderRepository;
        this.stateMachine = stateMachine;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public PaymentIntent createIntentForOrder(Order order, BigDecimal amount, String idempotencyKey) {
        Payment payment = new Payment(order.getId(), provider.name(), amount, order.getCurrency(), idempotencyKey);
        PaymentIntent intent = provider.createIntent(order, idempotencyKey);
        payment.setProviderPaymentId(intent.intentId());
        paymentRepository.save(payment);
        return intent;
    }

    @Transactional
    public WebhookOutcome processWebhook(String providerName, String rawBody, Map<String, String> headers) {
        PaymentResult result = provider.verifyWebhook(rawBody, headers);
        if (!result.valid()) {
            return WebhookOutcome.INVALID_SIGNATURE;
        }
        // Deduplicate: a replayed event is a no-op.
        if (webhookRepository.existsByProviderEventId(result.providerEventId())) {
            return WebhookOutcome.DUPLICATE;
        }
        // Persist the raw event before doing anything else. The unique constraint on
        // provider_event_id makes concurrent duplicates roll back, giving exactly-once.
        PaymentWebhookEvent event = webhookRepository.save(
                new PaymentWebhookEvent(providerName, result.providerEventId(), rawBody));

        try {
            Order order = orderRepository.findByOrderNumber(result.orderNumber())
                    .orElseThrow(() -> new NotFoundException("Order not found for webhook: " + result.orderNumber()));
            Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(order.getId())
                    .orElseThrow(() -> new NotFoundException("No payment for order " + order.getOrderNumber()));

            if (result.paid()) {
                if (order.getStatus() == OrderStatus.AWAITING_PAYMENT) {
                    payment.markPaid(result.providerEventId(), result.method(), Map.of("event", result.providerEventId()));
                    paymentRepository.save(payment);
                    inventoryService.deductByReference(ORDER_REF, order.getId());
                    stateMachine.transition(order, OrderStatus.PAID, "webhook:" + providerName, "Payment confirmed");
                }
            } else if (stateMachine.canTransition(order.getStatus(), OrderStatus.PAYMENT_FAILED)) {
                payment.markFailed(Map.of("event", result.providerEventId()));
                paymentRepository.save(payment);
                stateMachine.transition(order, OrderStatus.PAYMENT_FAILED, "webhook:" + providerName, "Payment failed");
            }
            event.markProcessed();
            webhookRepository.save(event);
            return WebhookOutcome.PROCESSED;
        } catch (RuntimeException ex) {
            log.error("Webhook processing failed for event {}", result.providerEventId(), ex);
            event.markError(ex.getMessage());
            webhookRepository.save(event);
            return WebhookOutcome.PROCESSED; // accepted; the gateway should stop retrying
        }
    }
}
