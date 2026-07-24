package com.sakai.backend.payment;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Every inbound webhook is persisted here before processing (spec 5.6), keyed by
 * a unique {@code providerEventId} for deduplication.
 */
@Entity
@Table(name = "payment_webhook_events")
public class PaymentWebhookEvent extends BaseEntity {

    @Column(nullable = false, length = 64)
    private String provider;

    @Column(name = "provider_event_id", nullable = false, unique = true)
    private String providerEventId;

    @Column(columnDefinition = "text")
    private String payload;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt = Instant.now();

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "processing_error", length = 1000)
    private String processingError;

    protected PaymentWebhookEvent() {
    }

    public PaymentWebhookEvent(String provider, String providerEventId, String payload) {
        this.provider = provider;
        this.providerEventId = providerEventId;
        this.payload = payload;
        this.receivedAt = Instant.now();
    }

    public void markProcessed() {
        this.processedAt = Instant.now();
        this.processingError = null;
    }

    public void markError(String error) {
        this.processedAt = Instant.now();
        this.processingError = error != null && error.length() > 1000 ? error.substring(0, 1000) : error;
    }

    public String getProviderEventId() {
        return providerEventId;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
