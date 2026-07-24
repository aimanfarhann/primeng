package com.sakai.backend.payment;

import com.sakai.backend.payment.PaymentService.WebhookOutcome;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
    public ResponseEntity<Void> receive(@PathVariable String provider, HttpServletRequest request) throws IOException {
        // Read the raw body directly so both JSON (mock) and form-encoded (Billplz)
        // callbacks work and the exact bytes are available for signature verification.
        String rawBody = new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> headers = new HashMap<>();
        Collections.list(request.getHeaderNames())
                .forEach(name -> headers.put(name.toLowerCase(), request.getHeader(name)));

        WebhookOutcome outcome = paymentService.processWebhook(provider, rawBody, headers);
        if (outcome == WebhookOutcome.INVALID_SIGNATURE) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok().build();
    }
}
