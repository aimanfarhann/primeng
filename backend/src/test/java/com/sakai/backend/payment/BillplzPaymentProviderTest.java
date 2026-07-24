package com.sakai.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sakai.backend.payment.PaymentProvider.PaymentResult;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Phase 9: Billplz money conversion, X-Signature verification, and fail-fast on
 * missing credentials. Live sandbox calls are out of the test suite (see
 * docs/billplz-sandbox-checklist.md); these are pure unit tests.
 */
class BillplzPaymentProviderTest {

    private static final String SIG_KEY = "test-x-signature-key";

    private BillplzPaymentProvider provider() {
        return new BillplzPaymentProvider("api-key", SIG_KEY, null, true, "http://backend", "http://frontend");
    }

    private String toForm(Map<String, String> params) {
        return params.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    private Map<String, String> callbackParams() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("id", "W_abc123");
        params.put("collection_id", "coll_1");
        params.put("paid", "true");
        params.put("state", "paid");
        params.put("amount", "9809");
        params.put("paid_amount", "9809");
        params.put("email", "buyer@example.com");
        params.put("reference_1", "ORD-20260101-0001");
        return params;
    }

    @Test
    void senConversionRoundTrips() {
        assertThat(BillplzPaymentProvider.toSen(new BigDecimal("98.09"))).isEqualTo(9809);
        assertThat(BillplzPaymentProvider.fromSen(9809)).isEqualByComparingTo("98.09");
        // Full round-trip and a few edges.
        assertThat(BillplzPaymentProvider.fromSen(BillplzPaymentProvider.toSen(new BigDecimal("98.09"))))
                .isEqualByComparingTo("98.09");
        assertThat(BillplzPaymentProvider.toSen(new BigDecimal("0.00"))).isZero();
        assertThat(BillplzPaymentProvider.toSen(new BigDecimal("1234.56"))).isEqualTo(123456);
    }

    @Test
    void validSignaturePassesAndMapsFields() {
        Map<String, String> params = callbackParams();
        String signature = BillplzPaymentProvider.computeXSignature(params, SIG_KEY);
        String body = toForm(params) + "&x_signature=" + signature;

        PaymentResult result = provider().verifyWebhook(body, Map.of());

        assertThat(result.valid()).isTrue();
        assertThat(result.paid()).isTrue();
        assertThat(result.orderNumber()).isEqualTo("ORD-20260101-0001");
        assertThat(result.providerEventId()).isEqualTo("W_abc123_paid"); // bill id + state
        assertThat(result.method()).isEqualTo("billplz");
    }

    @Test
    void tamperedPayloadIsRejected() {
        Map<String, String> params = callbackParams();
        String signature = BillplzPaymentProvider.computeXSignature(params, SIG_KEY);
        // Tamper: change the amount after signing — the recomputed signature no longer matches.
        params.put("amount", "1");
        String body = toForm(params) + "&x_signature=" + signature;

        assertThat(provider().verifyWebhook(body, Map.of()).valid()).isFalse();
    }

    @Test
    void missingSignatureIsRejected() {
        String body = toForm(callbackParams()); // no x_signature
        assertThat(provider().verifyWebhook(body, Map.of()).valid()).isFalse();
    }

    @Test
    void failsFastWhenApiKeyMissing() {
        assertThatThrownBy(() ->
                new BillplzPaymentProvider("", SIG_KEY, null, true, "http://backend", "http://frontend"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BILLPLZ_API_KEY");
    }

    @Test
    void failsFastWhenSignatureKeyMissing() {
        assertThatThrownBy(() ->
                new BillplzPaymentProvider("api-key", "  ", null, true, "http://backend", "http://frontend"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BILLPLZ_X_SIGNATURE_KEY");
    }
}
