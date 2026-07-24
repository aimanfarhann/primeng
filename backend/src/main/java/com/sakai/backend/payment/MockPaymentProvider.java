package com.sakai.backend.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.order.Order;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * The default provider. It hosts a local payment page at
 * {@code /mock-gateway/pay/{intentId}} whose buttons fire a real HMAC-signed
 * webhook to {@code /api/webhooks/payment/mock} — exercising the full
 * production-shaped flow with no external credentials.
 */
public class MockPaymentProvider implements PaymentProvider {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String webhookSecret;
    private final String backendBaseUrl;

    public MockPaymentProvider(String webhookSecret, String backendBaseUrl) {
        this.webhookSecret = webhookSecret;
        this.backendBaseUrl = backendBaseUrl;
    }

    @Override
    public PaymentIntent createIntent(Order order, String idempotencyKey) {
        String intentId = "mock_" + order.getOrderNumber();
        return new PaymentIntent(intentId, backendBaseUrl + "/mock-gateway/pay/" + intentId);
    }

    @Override
    public PaymentResult verifyWebhook(String rawBody, Map<String, String> headers) {
        String signature = headers.get("x-signature");
        String expected = HmacSigner.hmacSha256Hex(rawBody, webhookSecret);
        if (!HmacSigner.constantTimeEquals(expected, signature)) {
            return PaymentResult.invalid();
        }
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            boolean paid = "SUCCESS".equalsIgnoreCase(node.path("outcome").asText());
            return new PaymentResult(true, node.path("eventId").asText(), node.path("orderNumber").asText(),
                    paid, node.path("method").asText("card"));
        } catch (Exception e) {
            return PaymentResult.invalid();
        }
    }

    @Override
    public RefundResult refund(Payment payment, BigDecimal amount) {
        return new RefundResult(true, "mock_refund_" + UUID.randomUUID());
    }

    @Override
    public String name() {
        return "mock";
    }

    /** Used by the hosted gateway page to sign the webhook it fires. */
    public String sign(String body) {
        return HmacSigner.hmacSha256Hex(body, webhookSecret);
    }
}
