package com.sakai.backend.payment;

import com.sakai.backend.order.Order;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Payment gateway abstraction (spec 5.6). Implementations: {@code mock} (default)
 * and {@code billplz}.
 */
public interface PaymentProvider {

    /** Redirect target the shopper is sent to, to pay. */
    record PaymentIntent(String intentId, String redirectUrl) {
    }

    /** Result of verifying and parsing an inbound webhook. */
    record PaymentResult(boolean valid, String providerEventId, String orderNumber, boolean paid, String method) {
        public static PaymentResult invalid() {
            return new PaymentResult(false, null, null, false, null);
        }
    }

    record RefundResult(boolean success, String reference) {
    }

    PaymentIntent createIntent(Order order, String idempotencyKey);

    PaymentResult verifyWebhook(String rawBody, Map<String, String> headers);

    RefundResult refund(Payment payment, BigDecimal amount);

    String name();
}
