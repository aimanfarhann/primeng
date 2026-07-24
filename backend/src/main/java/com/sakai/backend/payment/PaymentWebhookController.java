package com.sakai.backend.payment;

import com.sakai.backend.payment.PaymentService.WebhookOutcome;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Inbound payment webhooks. The signature is verified first; the raw event is
 * persisted before processing and deduplicated, so replays are safe no-ops
 * (spec 5.6). Always returns 200 for accepted events; 401 on a bad signature.
 */
@RestController
@RequestMapping("/api/webhooks")
public class PaymentWebhookController {

    private final PaymentService paymentService;

    public PaymentWebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/payment/{provider}")
    public ResponseEntity<Void> receive(@PathVariable String provider,
                                        @RequestBody String rawBody,
                                        @RequestHeader Map<String, String> headers) {
        Map<String, String> lowerCaseHeaders = new HashMap<>();
        headers.forEach((k, v) -> lowerCaseHeaders.put(k.toLowerCase(), v));

        WebhookOutcome outcome = paymentService.processWebhook(provider, rawBody, lowerCaseHeaders);
        if (outcome == WebhookOutcome.INVALID_SIGNATURE) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok().build();
    }
}
