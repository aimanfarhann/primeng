package com.sakai.backend.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/**
 * A local hosted payment page (mock provider). The Success/Fail buttons fire a
 * real HMAC-signed webhook to {@code /api/webhooks/payment/mock}; Timeout fires
 * nothing (simulating a dropped gateway). The result page only reads status.
 */
@RestController
@RequestMapping("/mock-gateway")
public class MockGatewayController {

    private final String webhookSecret;
    private final String backendBaseUrl;
    private final String frontendBaseUrl;
    private final RestClient restClient = RestClient.create();

    public MockGatewayController(
            @Value("${app.payment.mock.webhook-secret}") String webhookSecret,
            @Value("${app.backend.base-url:http://localhost:8080}") String backendBaseUrl,
            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.webhookSecret = webhookSecret;
        this.backendBaseUrl = backendBaseUrl;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @GetMapping(value = "/pay/{intentId}", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String page(@PathVariable String intentId) {
        String orderNumber = orderNumberFrom(intentId);
        return """
                <!doctype html><html><head><meta charset="utf-8"><title>Mock Gateway</title>
                <style>body{font-family:system-ui;max-width:32rem;margin:4rem auto;text-align:center}
                button{font-size:1rem;padding:.75rem 1.5rem;margin:.5rem;border:0;border-radius:.5rem;cursor:pointer;color:#fff}
                .s{background:#16a34a}.f{background:#dc2626}.t{background:#6b7280}</style></head>
                <body><h2>Mock Payment Gateway</h2><p>Order <b>%s</b></p>
                <form method="post" action="%s/mock-gateway/pay/%s/success"><button class="s">Pay (Success)</button></form>
                <form method="post" action="%s/mock-gateway/pay/%s/fail"><button class="f">Fail</button></form>
                <form method="post" action="%s/mock-gateway/pay/%s/timeout"><button class="t">Timeout</button></form>
                </body></html>
                """.formatted(orderNumber, backendBaseUrl, intentId, backendBaseUrl, intentId, backendBaseUrl, intentId);
    }

    @PostMapping(value = "/pay/{intentId}/{outcome}", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String submit(@PathVariable String intentId, @PathVariable String outcome) {
        String orderNumber = orderNumberFrom(intentId);
        String returnUrl = frontendBaseUrl + "/shop/order/" + orderNumber;

        if ("timeout".equalsIgnoreCase(outcome)) {
            return resultPage("No webhook fired (gateway timeout simulated).", returnUrl);
        }

        boolean success = "success".equalsIgnoreCase(outcome);
        String eventId = "evt_" + intentId + "_" + System.identityHashCode(this) + "_" + outcome;
        String body = "{\"eventId\":\"" + eventId + "\",\"intentId\":\"" + intentId + "\",\"orderNumber\":\""
                + orderNumber + "\",\"outcome\":\"" + (success ? "SUCCESS" : "FAIL") + "\",\"method\":\"card\"}";
        String signature = HmacSigner.hmacSha256Hex(body, webhookSecret);

        try {
            restClient.post()
                    .uri(backendBaseUrl + "/api/webhooks/payment/mock")
                    .header("X-Signature", signature)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ignored) {
            // The gateway does not care about the app's response here.
        }

        return resultPage("Payment " + (success ? "succeeded" : "failed") + ".", returnUrl);
    }

    private String resultPage(String message, String returnUrl) {
        return """
                <!doctype html><html><head><meta charset="utf-8"><title>Mock Gateway</title>
                <style>body{font-family:system-ui;max-width:32rem;margin:4rem auto;text-align:center}</style></head>
                <body><h2>%s</h2><p><a href="%s">Return to store</a></p></body></html>
                """.formatted(message, returnUrl);
    }

    private String orderNumberFrom(String intentId) {
        return intentId.startsWith("mock_") ? intentId.substring("mock_".length()) : intentId;
    }
}
