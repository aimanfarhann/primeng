package com.sakai.backend.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.sakai.backend.order.Order;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Billplz sandbox provider (Bills API v3). Selected with
 * {@code app.payment.provider=billplz}; fails fast at startup if credentials are
 * missing. Slots into the existing {@link PaymentProvider} pipeline unchanged —
 * the webhook, not the redirect, is what moves an order to PAID (spec 5.6).
 *
 * <p>Billplz has no refund API in sandbox v3, so {@link #refund} is a recorded
 * manual refund (reference "MANUAL"); the money movement is done in the Billplz
 * dashboard. See docs/DECISIONS.md and docs/billplz-sandbox-checklist.md.
 */
public class BillplzPaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(BillplzPaymentProvider.class);
    private static final String SANDBOX_BASE = "https://www.billplz-sandbox.com/api";
    private static final String PRODUCTION_BASE = "https://www.billplz.com/api";

    private final String xSignatureKey;
    private final String backendBaseUrl;
    private final String frontendBaseUrl;
    private final RestClient client;
    private final AtomicReference<String> collectionId = new AtomicReference<>();

    public BillplzPaymentProvider(String apiKey, String xSignatureKey, String configuredCollectionId,
                                  boolean sandbox, String backendBaseUrl, String frontendBaseUrl) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("app.payment.provider=billplz but BILLPLZ_API_KEY is not set");
        }
        if (xSignatureKey == null || xSignatureKey.isBlank()) {
            throw new IllegalStateException("app.payment.provider=billplz but BILLPLZ_X_SIGNATURE_KEY is not set");
        }
        this.xSignatureKey = xSignatureKey;
        this.backendBaseUrl = backendBaseUrl;
        this.frontendBaseUrl = frontendBaseUrl;
        if (configuredCollectionId != null && !configuredCollectionId.isBlank()) {
            this.collectionId.set(configuredCollectionId.trim());
        }
        String basic = Base64.getEncoder().encodeToString((apiKey + ":").getBytes(StandardCharsets.UTF_8));
        this.client = RestClient.builder()
                .baseUrl(sandbox ? SANDBOX_BASE : PRODUCTION_BASE)
                .defaultHeader("Authorization", "Basic " + basic)
                .build();
        // Never log the API key; only note that the provider is wired.
        log.info("Billplz provider active (sandbox={}, collection={})",
                sandbox, this.collectionId.get() == null ? "lazy" : "configured");
    }

    // ---- Money conversion (Billplz wants integer sen) ----

    /** RM (BigDecimal, 2dp) → integer sen. RM 98.09 → 9809. */
    static int toSen(BigDecimal ringgit) {
        return ringgit.movePointRight(2).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    /** Integer sen → RM (BigDecimal, 2dp). 9809 → RM 98.09. */
    static BigDecimal fromSen(int sen) {
        return BigDecimal.valueOf(sen).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY);
    }

    @Override
    public PaymentIntent createIntent(Order order, String idempotencyKey) {
        String collection = ensureCollection();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("collection_id", collection);
        form.add("email", order.getCustomerEmail());
        form.add("name", payerName(order));
        form.add("amount", String.valueOf(toSen(order.getGrandTotal())));
        form.add("callback_url", backendBaseUrl + "/api/webhooks/payment/billplz");
        form.add("redirect_url", frontendBaseUrl + "/shop/order/" + order.getOrderNumber());
        form.add("description", "Order " + order.getOrderNumber());
        form.add("reference_1_label", "Order");
        form.add("reference_1", order.getOrderNumber());

        JsonNode bill = client.post().uri("/v3/bills")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        return new PaymentIntent(bill.path("id").asText(), bill.path("url").asText());
    }

    @Override
    public PaymentResult verifyWebhook(String rawBody, Map<String, String> headers) {
        Map<String, String> params = parseForm(rawBody);
        String provided = params.get("x_signature");
        if (provided == null) {
            return PaymentResult.invalid();
        }
        String expected = computeXSignature(params, xSignatureKey);
        if (!HmacSigner.constantTimeEquals(expected, provided)) {
            return PaymentResult.invalid();
        }
        String billId = params.get("id");
        String state = params.getOrDefault("state", "");
        boolean paid = "true".equalsIgnoreCase(params.getOrDefault("paid", "false"));
        String orderNumber = params.get("reference_1");
        // Dedupe on bill id + state so a settled callback processes exactly once.
        return new PaymentResult(true, billId + "_" + state, orderNumber, paid, "billplz");
    }

    @Override
    public RefundResult refund(Payment payment, BigDecimal amount) {
        // Billplz sandbox v3 has no refund API. Record it locally; the money movement
        // is performed manually in the Billplz dashboard (see docs/DECISIONS.md / docs/README.md).
        log.warn("Billplz refund for payment {} recorded as MANUAL — complete it in the Billplz dashboard",
                payment.getId());
        return new RefundResult(true, "MANUAL");
    }

    @Override
    public String name() {
        return "billplz";
    }

    // ---- Internals ----

    /** Uses the configured collection when present, otherwise lazily creates one and caches it. */
    private String ensureCollection() {
        String existing = collectionId.get();
        if (existing != null) {
            return existing;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("title", "Sakai Store");
        JsonNode created = client.post().uri("/v4/collections")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        collectionId.compareAndSet(null, created.path("id").asText());
        return collectionId.get();
    }

    private String payerName(Order order) {
        String email = order.getCustomerEmail();
        return (email == null || email.isBlank()) ? "Customer" : email;
    }

    /**
     * Billplz X Signature: the source is every parameter except {@code x_signature},
     * sorted by key ascending, each rendered as {@code key + value}, joined by "|",
     * then HMAC-SHA256 with the X Signature key.
     */
    static String computeXSignature(Map<String, String> params, String key) {
        String source = new TreeMap<>(params).entrySet().stream()
                .filter(e -> !"x_signature".equals(e.getKey()))
                .map(e -> e.getKey() + e.getValue())
                .collect(Collectors.joining("|"));
        return HmacSigner.hmacSha256Hex(source, key);
    }

    private Map<String, String> parseForm(String body) {
        Map<String, String> params = new LinkedHashMap<>();
        if (body == null || body.isBlank()) {
            return params;
        }
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                params.put(decode(pair), "");
            } else {
                params.put(decode(pair.substring(0, eq)), decode(pair.substring(eq + 1)));
            }
        }
        return params;
    }

    private String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
