package com.sakai.backend.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects the active {@link PaymentProvider} from {@code app.payment.provider}.
 * Only the chosen provider is constructed, so Billplz fails fast at startup when
 * its credentials are missing.
 */
@Configuration
public class PaymentConfig {

    @Bean
    public PaymentProvider paymentProvider(
            @Value("${app.payment.provider:mock}") String provider,
            @Value("${app.payment.mock.webhook-secret}") String mockWebhookSecret,
            @Value("${app.backend.base-url:http://localhost:8080}") String backendBaseUrl,
            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl,
            @Value("${BILLPLZ_API_KEY:}") String billplzApiKey,
            @Value("${BILLPLZ_X_SIGNATURE_KEY:}") String billplzXSignatureKey,
            @Value("${BILLPLZ_COLLECTION_ID:}") String billplzCollectionId,
            @Value("${BILLPLZ_SANDBOX:true}") boolean billplzSandbox) {
        if ("billplz".equalsIgnoreCase(provider)) {
            return new BillplzPaymentProvider(billplzApiKey, billplzXSignatureKey, billplzCollectionId,
                    billplzSandbox, backendBaseUrl, frontendBaseUrl);
        }
        return new MockPaymentProvider(mockWebhookSecret, backendBaseUrl);
    }
}
