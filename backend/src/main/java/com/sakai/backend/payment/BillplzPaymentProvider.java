package com.sakai.backend.payment;

import com.sakai.backend.order.Order;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Billplz sandbox provider. Selected with {@code app.payment.provider=billplz}.
 * Fails fast at startup if credentials are absent (never at request time).
 */
public class BillplzPaymentProvider implements PaymentProvider {

    private final String apiKey;
    private final String xSignatureKey;

    public BillplzPaymentProvider(String apiKey, String xSignatureKey) {
        if (apiKey == null || apiKey.isBlank() || xSignatureKey == null || xSignatureKey.isBlank()) {
            throw new IllegalStateException(
                    "Billplz payment provider selected (app.payment.provider=billplz) but BILLPLZ_API_KEY "
                            + "and/or BILLPLZ_X_SIGNATURE environment variables are not set");
        }
        this.apiKey = apiKey;
        this.xSignatureKey = xSignatureKey;
    }

    @Override
    public PaymentIntent createIntent(Order order, String idempotencyKey) {
        // Would call the Billplz sandbox "create bill" API using apiKey and return
        // the bill URL. Left as an integration point (sandbox creds required).
        throw new UnsupportedOperationException("Billplz sandbox integration is not wired in this build");
    }

    @Override
    public PaymentResult verifyWebhook(String rawBody, Map<String, String> headers) {
        // Billplz signs callbacks with x_signature (HMAC over sorted params using xSignatureKey).
        throw new UnsupportedOperationException("Billplz sandbox integration is not wired in this build");
    }

    @Override
    public RefundResult refund(Payment payment, BigDecimal amount) {
        throw new UnsupportedOperationException("Billplz sandbox integration is not wired in this build");
    }

    @Override
    public String name() {
        return "billplz";
    }
}
